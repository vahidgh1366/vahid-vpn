// bridge-hello for Linux: same relay as Windows (see main_windows.go); urgent data via MSG_OOB,
// and SO_BINDTODEVICE to leave past Vahid VPN Bridge's own TUN adapter when it holds the default route.
package main

import (
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/netip"
	"os"
	"strconv"
	"strings"
	"syscall"
	"time"

	"golang.org/x/sys/unix"
)

const dialTimeout = 10 * time.Second

func main() {
	args := os.Args[1:]
	switch {
	case len(args) == 3 && args[0] == "relay":
		port, err := strconv.ParseUint(args[1], 10, 16)
		style, err2 := strconv.Atoi(args[2])
		if err != nil || err2 != nil {
			fail("bad arguments")
		}
		l, err := net.Listen("tcp4", fmt.Sprintf("127.0.0.1:%d", port))
		if err != nil {
			fail(err.Error())
		}
		fmt.Println("ready")
		go func() {
			_, _ = io.Copy(io.Discard, os.Stdin)
			os.Exit(0)
		}()
		serve(l, style)
	case len(args) == 1 && args[0] == "network":
		_ = json.NewEncoder(os.Stdout).Encode(currentNetwork())
	default:
		fail("usage: bridge-hello relay <port> <style> | network")
	}
}

func fail(text string) {
	fmt.Fprintln(os.Stderr, text)
	os.Exit(1)
}

func serve(l net.Listener, style int) {
	for {
		c, err := l.Accept()
		if err != nil {
			time.Sleep(50 * time.Millisecond)
			continue
		}
		go func() {
			defer c.Close()
			if err := relay(c, style); err != nil {
				fmt.Fprintln(os.Stderr, err)
			}
		}()
	}
}

func relay(c net.Conn, style int) error {
	_ = c.SetDeadline(time.Now().Add(dialTimeout))
	to, err := socksRequest(c)
	if err != nil {
		return err
	}
	out, err := dial(to)
	if err != nil {
		_ = reply(c, replyUnreachable)
		return err
	}
	defer out.Close()
	if err := reply(c, replyOK); err != nil {
		return err
	}
	_ = c.SetDeadline(time.Time{})
	hello, err := readHello(c)
	if err != nil {
		return err
	}
	for i, p := range split(hello, style) {
		if i > 0 {
			time.Sleep(pause)
		}
		if p.oob {
			err = sendUrgent(out, p.data)
		} else {
			_, err = out.Write(p.data)
		}
		if err != nil {
			return err
		}
	}
	done := make(chan struct{}, 2)
	go func() { _, _ = io.Copy(out, c); done <- struct{}{} }()
	go func() { _, _ = io.Copy(c, out); done <- struct{}{} }()
	<-done
	return nil
}

func sendUrgent(c *net.TCPConn, data []byte) error {
	raw, err := c.SyscallConn()
	if err != nil {
		return err
	}
	var sendErr error
	err = raw.Control(func(fd uintptr) {
		sendErr = unix.Sendmsg(int(fd), data, nil, nil, unix.MSG_OOB)
	})
	if err != nil {
		return err
	}
	return sendErr
}

// defaultDevs lists devices holding a default route (IPv4), best metric first is not guaranteed;
// pickRoute in hello.go chooses a hardware-looking one. /proc/net/route fields are hex.
func defaultRoutes(v6 bool) []route {
	if v6 {
		return nil
	}
	data, err := os.ReadFile("/proc/net/route")
	if err != nil {
		return nil
	}
	var out []route
	for _, line := range strings.Split(string(data), "\n")[1:] {
		f := strings.Fields(line)
		if len(f) < 8 || f[1] != "00000000" {
			continue
		}
		gw, _ := strconv.ParseUint(f[2], 16, 32)
		metric, _ := strconv.ParseUint(f[6], 10, 64)
		name := f[0]
		hardware := !strings.HasPrefix(name, "tun") && !strings.HasPrefix(name, "tap") && !strings.HasPrefix(name, "wg") && name != vpnAdapter
		out = append(out, route{
			name:     name,
			metric:   metric,
			hardware: hardware,
			gateway:  netip.AddrFrom4([4]byte{byte(gw), byte(gw >> 8), byte(gw >> 16), byte(gw >> 24)}),
		})
	}
	return out
}

func dial(to netip.AddrPort) (*net.TCPConn, error) {
	d := net.Dialer{Timeout: dialTimeout}
	// If our own TUN holds a default route, bind to the physical device so the urgent byte
	// stays in the real TCP stream instead of being rebuilt by sing-box.
	routes := defaultRoutes(to.Addr().Is6())
	ownTun := false
	for _, r := range routes {
		if r.name == vpnAdapter || strings.HasPrefix(r.name, "tun") {
			ownTun = true
		}
	}
	if ownTun {
		if r, ok := pickRoute(routes); ok {
			dev := r.name
			d.Control = func(_, _ string, raw syscall.RawConn) error {
				var setErr error
				err := raw.Control(func(fd uintptr) {
					setErr = unix.SetsockoptString(int(fd), unix.SOL_SOCKET, unix.SO_BINDTODEVICE, dev)
				})
				if err != nil {
					return err
				}
				return setErr
			}
		}
	}
	c, err := d.Dial("tcp", to.String())
	if err != nil {
		return nil, err
	}
	return c.(*net.TCPConn), nil
}

type network struct {
	Adapter string `json:"adapter,omitempty"`
	Gateway string `json:"gateway,omitempty"`
	MAC     string `json:"mac,omitempty"`
}

func currentNetwork() network {
	r, ok := pickRoute(defaultRoutes(false))
	if !ok {
		return network{}
	}
	n := network{Adapter: r.name}
	if r.gateway.IsValid() && !r.gateway.IsUnspecified() {
		n.Gateway = r.gateway.String()
		if data, err := os.ReadFile("/proc/net/arp"); err == nil {
			for _, line := range strings.Split(string(data), "\n")[1:] {
				f := strings.Fields(line)
				if len(f) >= 6 && f[0] == n.Gateway && f[3] != "00:00:00:00:00:00" {
					n.MAC = f[3]
				}
			}
		}
	}
	return n
}
