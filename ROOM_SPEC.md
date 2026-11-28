# Room mode: spec for the real app (v2.0, branch v2-room-mode)

Source of truth for the look and behaviour: `docs/demo/RoomView.dc.html` (the room itself) and `docs/demo/Main.dc.html` (how it sits inside the Pantry screen). Match the demo's look; do not redesign it. Do not touch the existing Scroll and Pages views.

## Where it lives
- Third option in Settings > "Pantry view": **Kitchen room** ("Drag food between shelves, like real life."), next to Scroll and Pages. Small preview icon like the other two.
- Chosen in room mode, the Pantry tab shows: the normal Pantry header (mascot, title, item count, settings), then the room. The search bar, list and "+ Add" button are hidden in room mode. Bottom tabs (Pantry / Eat soon / Ideas) stay.
- Room shows at 0.8 scale inside the Pantry screen (312 x 675 of a 390 x 844 design space).
- **Full screen:** small expand button at the room's top right, and a two-finger spread gesture, enter full screen (scale 1.0, covers the tabs). Pinch in, or the same button (now a shrink icon), exits. Same room instance: nothing resets.

## The room (design space 390 x 844)
Zones (name, x, y, w, h, shelves' top y):
- Cupboard (wood double doors): 14,76 362x176, 2 shelves at y 88 and 166, 6 items per shelf
- Fridge (steel double doors): 24,272 162x272, 3 shelves at 282/370/458, 3 per shelf
- Freezer (drawer): 24,556 162x196, 2 shelves at 562/656, 3 per shelf
- Counter (open, no door): 206,280 170x174, 2 shelves at 290/376, 3 per shelf
- Under-counter cupboard (white double doors): 206,466 170x134, 1 shelf at 522, 3 per shelf
- Shopping bag (open): 208,644 166x124, 1 shelf at 672, 3 per shelf. Newly added items land here until put away.
Items are 48 px drawn icons or product photos, spaced 54 px apart on a shelf, with a quantity badge when qty > 1.

## Behaviour
- Tap a door to open it (hinge animation, 0.5 s with the curve cubic-bezier(.3,.7,.3,1)); tap the door edge to close. Fridge door shows a small peek of what is inside and the count of "eat soon" items. Reduced-motion: no animation.
- **Drag an item** (pointer down, move, up): it lifts (scale 1.15, slight tilt), follows the finger, and drops onto the nearest shelf with a free slot in the zone under the finger. Dropping outside any zone, or on a full zone, snaps it back.
- Hovering a closed zone while dragging opens its door.
- While dragging: the item's **suggested home** zone glows green; the zone under the finger glows orange if it is not the home.
- "Put away" / auto-sort button: moves every item to its suggested home and opens all doors.
- Items soon to expire show the existing "eat soon" marker.
- First open shows a small "Your kitchen" coach card (tap a door, drag food, green glow = usual place) with a "Got it" button; show once.

## What the real app must add (decide in the plan, keep simple)
1. **Data:** each item gets a stored `location` (cupboard / fridge / freezer / counter / under-counter / bag) and shelf order, plus a derived **suggested home** from its category/name (e.g. meat, dairy, salad -> fridge; frozen -> freezer; tins, pasta, noodles, rice -> cupboard; bread, bananas, apples -> counter; onions, potatoes -> under-counter). The user's manual choice always wins and is remembered. Existing items get their suggested home on migration.
2. **Database migration** (never destructive) and **backup/restore**: new fields are optional in data.json; old backups still import, with defaults filled in.
3. **Many items:** the real pantry has more items than slots. Propose a clear overflow behaviour (e.g. a "+N more" chip opening a list, or scrolling shelves) that still allows moving items between zones.
4. **Accessibility:** dragging must have a non-drag alternative: tap an item, then "Move to..." menu. Content descriptions like the demo ("Drag Milk, now in Fridge"). 48 dp touch targets. Respect reduced motion.
5. **Undo** for moves (snackbar), consistent with the existing "Use up" undo.
6. Tests for: suggested-home mapping, migration, backup round trip with and without the new fields, move logic and capacity.

## Out of scope for now
- Changing use-by dates when an item moves (e.g. fridge -> freezer). Park this as a later idea.
