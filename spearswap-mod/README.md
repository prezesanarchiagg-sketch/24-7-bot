# Spear Swap

A small client-side Fabric mod for Minecraft 1.21.11 and 1.21.1. It adds hotbar swap keys, so one key press takes you straight to a weapon.

Downloads: `downloads/spearswap-1.1.0+fabric-1.21.11.jar` and `downloads/spearswap-1.1.0+fabric-1.21.1.jar` (needs Fabric API). Only you need it; it works on any server.

## Keys

| Key | Default | What it does |
|---|---|---|
| Swap to spear | R | Switches to your best spear (netherite first) and jabs straight away. On 1.21.1, which has no spears, it picks a trident. |
| Swap to mace | H | Switches to your mace. |
| Swap to sword | not set | Switches to your best sword. |
| Swap to axe | not set | Switches to your best axe. |
| Auto swap on/off | not set | Turns auto swap (below) on or off. |
| Open settings | J | Opens the Spear Swap settings. `/spearswap` does the same. |

**Changing keys in game:** press **J** (or type `/spearswap`), click a key's button, then press the new key or mouse button. Esc leaves it unbound. They're also under Options > Controls > Key Binds > Spear Swap.

The mod reads the keys straight from the keyboard. So they still work if another mod or control uses the same key.

**Insta jab:** the spear key switches to the spear and attacks for you, like a left click. Pressing it while you're already holding the spear jabs again. Minecraft only lets a spear jab once it's charged, which takes about a second after you switch to it. The mod jabs the moment it's allowed. In the settings screen you can turn this off, or make the mace, sword and axe keys attack too.

- If the item isn't in your hotbar but is in your inventory, it is moved into an empty hotbar slot (or the slot you're holding) and selected.
- Pressing a key again while holding that item (with its attack off) takes you back to the slot you were on before.

## Auto swap

Off by default. Turn it on in the J settings screen, with its key, or in the config file. When you jab with a spear, it switches to a follow-up weapon:
- the mace if you are falling,
- otherwise your sword,
- otherwise your axe.

Half a second later it switches back to the spear. The follow-up weapon has to be in your hotbar.

## Config: `config/spearswap.properties`

- `autoSwap` (false)
- `backTicks` (10): how long to hold the follow-up weapon; 20 = 1 second.
- `autoWeapon` (auto): `auto`, `mace`, `sword` or `axe`.
- `pullFromInventory` (true)
- `pressAgainToGoBack` (true)
- `spearKeyAttacks` (true), `maceKeyAttacks`, `swordKeyAttacks`, `axeKeyAttacks` (false)

All of these can also be changed in the J settings screen.

Some servers don't allow mods that switch items for you. Check the rules before using auto swap there.
