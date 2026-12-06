# Icon Lab design

One screen, dark, one accent. Follows the shared Design Language: gray backgrounds, the accent is the only loud thing, ombre buttons.

## System
- Colors: bg #1B1B1E, card #26262D, raised #2E2E36, outline #3A3A43, text #F5F5F7, muted #A0A0AA, accent sage #6F9C7E, ombre top = accent lightened 20% per channel (#8CB098), label on accent #1B1B1E.
- Type: Manrope. Title 30/36 ExtraBold, Heading 18/24 SemiBold, Body 15/22 Medium, Caption 13/18 Medium muted, Label 11/16 SemiBold.
- Primary button: vertical gradient (ombre), 18dp corners, 6dp shadow at rest and 2dp pressed, pressed shrinks to 0.94 with a 15% black overlay.

## Screen
1. Image card: tap to choose a picture, shape picker inside the card, no title.
2. Name card: optional name, empty every time the app opens.
3. One button: "Add to home screen", or "Update icon" when a pinned icon was opened from the home screen.
- The launcher draws its own add-to-home dialog. The app only supplies the widget preview shown in it.
- Tapping a pinned icon opens the app on that icon so the picture, shape or name can change.
