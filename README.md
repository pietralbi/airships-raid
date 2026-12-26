# Airships Raid

Win a battle against an enemy town or city in the single-player campaign and choose Raid in the victory panel. Collect loot immediately and leave the settlement under its current ruler. Your troops stay to resupply.

![Raid at Stormness showing an immediate payout of $72](stormness.png)

## When Raid appears

Win a town or city battle in the single-player campaign as the sole attacking empire with at least one surviving ship in your attacking fleets. Scroll down to **Raid** in the victory panel. Interceptions, multiplayer battles and recaptures of settlements originally belonging to your empire use the usual options.

Choose Raid to collect the money immediately. The defender keeps the settlement, even if it is their last one. There is no takeover period. You can still choose any of the usual takeover methods instead.

## Income and devastation

**Loot = 12 × monthly income × (5 - existing devastation) / 5**, rounded down to whole dollars.

Raid uses the settlement's adjusted monthly income with normal income modifiers, excluding devastation and temporary takeover effects. Each existing point of devastation cuts the original payout by 20%. The game credits the loot once, up to the maximum treasury balance.

| Existing devastation | Share of annual income | Loot at $20/month | Devastation after raid |
| ---: | ---: | ---: | ---: |
| 0 | 100% | $240 | 2 |
| 1 | 80% | $192 | 3 |
| 2 | 60% | $144 | 4 |
| 3 | 40% | $96 | 5 |
| 4 | 20% | $48 | 5 |
| 5 | 0% | $0 | 5 |

The payout uses devastation **before** the raid. Each raid then adds two points, capped at five. With no recovery between raids, an intact $20/month town pays $240, then $144, then $48. At five devastation you can still raid for $0 and incur the other effects.

In the screenshot, Stormness earns $15 per month before devastation. Three existing points cut the $180 annual payout by $108, leaving **$72**. The raid brings devastation to five.

## Reputation and unrest

- **Reputation** drops by two if the campaign enables it. With only one point you lose one, and at zero you lose nothing.
- **Unrest** uses the defender's bonuses to determine both the amount and duration. Stormness shows 30 unrest for five months. A fresh raid resets the game's Recent Raid timer. The effect persists through saves and expires normally.

## Fleet behavior

Attacking fleets at the settlement stay there and can replenish supplies. They need no retreat order. While they hold position, the game skips the automatic siege check for those fleets. Friendly fleets at the same location can share this protection. The holding state survives saving and loading and clears when a fleet changes location.

## Heroes

Raid uses the game's **Pillage** takeover event for heroes. The victory panel previews the resulting hero stat changes, and choosing Raid applies that event once. The hero event follows Pillage rules while the settlement stays under its current ruler.

## Installation

Install Airships Mod Loader (AML) 0.1.7 first. Requires Airships: Conquer the Skies 1.2.15.3 on Steam for Windows.

Subscribe, start Airships, wait for Steam to sync and quit the game. Open %APPDATA%\AirshipsGame\steam\mods and search its subfolders for Install-Raid.cmd. Run it beside Raid-0.1.4-windows.zip. Choose Install or Update / Reinstall, then launch the game through AML.

For manual setup, extract the entire ZIP and run Raid.cmd.

## Build

Run `./build.ps1` with Python, a JDK with ASM and Java 8 target support, and AML built in ../AirshipsModLoader/out. Override paths with -Game, -Jdk and -Aml. The build runs tests before writing dist/raid.jar. Run `python package.py` to package the Windows installer.
