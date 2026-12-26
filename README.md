# Airships Raid

Win a battle against an enemy town or city in the single-player campaign and choose Raid in the victory panel. Collect loot immediately and leave the settlement under its current ruler. Your troops stay to resupply.

An intact settlement pays up to a year of income. Each point of existing devastation cuts the payout by 20%. A raid adds two devastation, up to five, and causes temporary unrest. Check the panel for the payout and reputation cost before deciding.

![Raid at Stormness showing an immediate payout of $72](stormness.png)

## Installation

Install Airships Mod Loader (AML) 0.1.7 first. Requires Airships: Conquer the Skies 1.2.15.3 on Steam for Windows.

Subscribe, start Airships, wait for Steam to sync and quit the game. Open %APPDATA%\AirshipsGame\steam\mods and search its subfolders for Install-Raid.cmd. Run it beside Raid-0.1.4-windows.zip. Choose Install or Update / Reinstall, then launch the game through AML.

For manual setup, extract the entire ZIP and run Raid.cmd.

## Build

Run `./build.ps1` with Python, a JDK with ASM and Java 8 target support, and AML built in ../AirshipsModLoader/out. Override paths with -Game, -Jdk and -Aml. The build runs tests before writing dist/raid.jar. Run `python package.py` to package the Windows installer.
