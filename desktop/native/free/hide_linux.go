package main

import "os/exec"

// No console window to hide on Linux.
func hide(cmd *exec.Cmd) {}
