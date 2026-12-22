// Sets the Windows exe icon + version strings without wine/rcedit (pure JS resedit),
// because win.signAndEditExecutable is off when building on Linux.
const fs = require('node:fs')
const path = require('node:path')
const ResEdit = require('resedit')

exports.default = async function afterPack(context) {
  if (context.electronPlatformName !== 'win32') return
  const exe = path.join(context.appOutDir, `${context.packager.appInfo.productName}.exe`)
  const icoPath = path.join(context.outDir, '.icon-ico', 'icon.ico')
  if (!fs.existsSync(exe) || !fs.existsSync(icoPath)) return
  const data = fs.readFileSync(exe)
  const exeFile = ResEdit.NtExecutable.from(data)
  const res = ResEdit.NtExecutableResource.from(exeFile)
  const iconFile = ResEdit.Data.IconFile.from(fs.readFileSync(icoPath))
  ResEdit.Resource.IconGroupEntry.replaceIconsForResource(res.entries, 1, 1033, iconFile.icons.map((i) => i.data))
  const version = context.packager.appInfo.version
  const [a, b, c] = version.split('.').map(Number)
  const vi = ResEdit.Resource.VersionInfo.fromEntries(res.entries)[0]
  if (vi) {
    vi.setFileVersion(a, b, c, 0, 1033)
    vi.setProductVersion(a, b, c, 0, 1033)
    vi.setStringValues(
      { lang: 1033, codepage: 1200 },
      {
        ProductName: 'Vahid VPN Bridge Private',
        FileDescription: 'Vahid VPN Bridge Private — سازنده وحید غیبی (vahidgheiby.ir)',
        CompanyName: 'وحید غیبی',
        LegalCopyright: 'GPL-3.0-or-later',
        OriginalFilename: 'Vahid VPN Bridge Private.exe'
      }
    )
    vi.outputToResourceEntries(res.entries)
  }
  res.outputResource(exeFile)
  fs.writeFileSync(exe, Buffer.from(exeFile.generate()))
  console.log('afterPack: icon/version set on', exe)
}
