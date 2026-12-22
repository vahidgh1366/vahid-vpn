// The app icon is the chosen winged-V artwork (resources/icon.png; the sidebar
// uses src/renderer/src/assets/logos/winged-v.webp, resized from the same art).
// It is not drawn from geometry any more: regenerating the old bridge mark here
// would silently replace the final icon, so this script only checks it exists.
import { existsSync, statSync } from 'node:fs'
import { join } from 'node:path'

const icon = join(__dirname, '..', 'resources', 'icon.png')
const sidebar = join(__dirname, '..', 'src', 'renderer', 'src', 'assets', 'logos', 'winged-v.webp')
for (const file of [icon, sidebar]) {
  if (!existsSync(file) || statSync(file).size === 0) throw new Error(`Missing winged-V icon artwork: ${file}`)
}
console.log('Winged-V icon artwork present (resources/icon.png + sidebar winged-v.webp); nothing to regenerate.')
