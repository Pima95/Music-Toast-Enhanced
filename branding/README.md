# Music Toast Enhanced branding

- `source/icon-32.png`: editable 32 × 32 pixel-art icon master.
- `source/logo-176x40.png`: editable 176 × 40 layout and toast master, with the original unscaled icon preview.
- `logo.png`: 1232 × 280 final composite. Crop the icon master to its nontransparent bounds (28 × 28 at x=2, y=2), scale it exactly 8× and place it at (14, 28). Scale the toast/layout master exactly 7×, retaining the region x ≥ 252 in the export. Both visible elements are 224 pixels high, with a 14-pixel gap. No fractional pixel scaling is used.
- `../common/src/main/resources/assets/musictoastenhanced/icon.png`: 512 × 512 square icon, exported at 16× nearest-neighbor and shared by Fabric and NeoForge.

All artwork uses an indexed palette and transparent outer background. Preserve integer scaling and avoid antialiasing when editing or exporting. The extended logo is intended for the project README and distribution-page descriptions; the square icon is intended for mod lists and distribution-platform icons.

The existing extended logo still contains the former name. Its artwork is retained until the lettering can be revised pixel-perfect; the square icon is already name-independent.
