// Regenerates build/icon.icns from resources/icon.png (1024x1024).
// On macOS this uses the native sips + iconutil. The committed icon.icns was
// generated on Linux (PNG entries in an icns container) so the config is
// complete before a Mac exists; regenerate + eyeball it on the Mac anyway.
import { execFileSync } from 'node:child_process'
import { mkdirSync, rmSync } from 'node:fs'
import { join } from 'node:path'

if (process.platform !== 'darwin') {
  console.error('make-icns: needs macOS (sips/iconutil). build/icon.icns is already committed; nothing changed.')
  process.exit(1)
}
const root = join(import.meta.dirname, '..')
const iconset = join(root, 'build', 'icon.iconset')
rmSync(iconset, { recursive: true, force: true })
mkdirSync(iconset, { recursive: true })
for (const size of [16, 32, 128, 256, 512]) {
  execFileSync('sips', ['-z', String(size), String(size), join(root, 'resources', 'icon.png'),
    '--out', join(iconset, `icon_${size}x${size}.png`)])
  execFileSync('sips', ['-z', String(size * 2), String(size * 2), join(root, 'resources', 'icon.png'),
    '--out', join(iconset, `icon_${size}x${size}@2x.png`)])
}
execFileSync('iconutil', ['-c', 'icns', iconset, '-o', join(root, 'build', 'icon.icns')])
console.log('build/icon.icns regenerated')
