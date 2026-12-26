package raid;

import com.zarkonnen.airships.*;
import com.zarkonnen.catengine.Draw;
import com.zarkonnen.catengine.Fount;
import com.zarkonnen.catengine.Hook;
import com.zarkonnen.catengine.Hooks;
import com.zarkonnen.catengine.Img;
import com.zarkonnen.catengine.util.Clr;
import com.zarkonnen.catengine.util.Pt;
import com.zarkonnen.catengine.util.Rect;
import com.zarkonnen.catengine.util.ScreenMode;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;

public final class Test {
    public static void main(String[] args) throws Exception {
        for (String name : new String[]{"CampaignWorld", "City", "StrategicScreen", "TakeoverOptionsAdapter",
                "TakeoverOptionsAdapter$1", "CampaignWorld$51"}) {
            Class.forName("com.zarkonnen.airships." + name, false, Test.class.getClassLoader())
                    .getDeclaredMethods();
        }
        assert Raid.Campaign.class.isAssignableFrom(CampaignWorld.class);
        assert Raid.Income.class.isAssignableFrom(City.class);
        int[] expected = {240,192,144,96,48,0};
        for (int i = 0; i < expected.length; i++) assert Raid.payout(20, i) == expected[i];
        System.out.println("AML transformations verified. Payout scale passed.");
        String data = new String(Files.readAllBytes(Paths.get(args[0], "data", "TakeoverMethod", "methods.json")), "UTF-8");
        JSONArray definitions = new JSONArray(data);
        HashMap<String, Object> methods = new HashMap<>();
        for (int i = 0; i < definitions.length(); i++) {
            TakeoverMethod method = new TakeoverMethod(definitions.getJSONObject(i));
            methods.put(method.name, method);
        }
        Loadable.map.put(TakeoverMethod.class, methods);
        JSONArray stats = new JSONArray(new String(Files.readAllBytes(
                Paths.get(args[0], "data", "EmpireStat", "stats.json")), "UTF-8"));
        for (int i = 0; i < stats.length(); i++) {
            JSONObject stat = stats.getJSONObject(i);
            if (stat.getString("name").startsWith("POST_RAID_UNREST")) new EmpireStat(stat);
        }
        EHeroes.it.enabled = false;
        AGame.FOUNT = AGame.BIG_FOUNT = allocate(Fount.class);
        set(AGame.FOUNT, "lineHeight", 18);
        for (String method : new String[]{"RAID", "GENTLE", "BRUTAL", "PILLAGE"}) {
            new Fixture().victory(method, 0);
        }
        new Fixture().victory("RAID", 2);
        new Fixture().victory("RAID", 3);
        new Fixture().victory("RAID", 5);
        Fixture repeat = new Fixture();
        repeat.victory("RAID", 0);
        repeat.attackAgain();
        repeat.victory("RAID", 2);
        repeat.attackAgain();
        repeat.victory("RAID", 4);
        assert repeat.player.getMoney() == 532 && repeat.town.getEconomicDamage() == 5;
        System.out.println("Three raids on the same town paid $240, $144 and $48.");
        Fixture ground = new Fixture();
        ground.ship.type = ShipType.LANDSHIP;
        ground.map.toggles.add(ConquestToggle.SUPPLY);
        ground.victory("RAID", 1);
        System.out.println("Landship withdrew along the road with supply enabled.");
        ground.town.tick(55999, ground.defender, ground.map);
        assert ground.town.postRaidCooldown == 1;
        ground.town.tick(1, ground.defender, ground.map);
        assert ground.town.postRaidCooldown == 0 && ground.town.postRaidCooldownInitial == 0;
        System.out.println("Recent Raid unrest expired after five months.");
        Fixture vanilla = new Fixture();
        vanilla.world.fakeMultiplayerForTesting = true;
        vanilla.screen.postCombat();
        assert !Raid.waiting(vanilla.world) && vanilla.map.owner(vanilla.town) == vanilla.player;
        assert vanilla.town.takeoverNeeded;
        System.out.println("Multiplayer bypass passed.");
    }

    // Construct a small in-memory campaign without the game's display, Steam or disk saves.
    private static <T> T allocate(Class<T> type) throws Exception {
        Class<?> unsafe = Class.forName("sun.misc.Unsafe");
        Field field = unsafe.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return type.cast(unsafe.getMethod("allocateInstance", Class.class).invoke(field.get(null), type));
    }

    private static void set(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static Empire empire(int id, String name) throws Exception {
        Constructor<Empire> constructor = Empire.class.getDeclaredConstructor(int.class, String.class);
        constructor.setAccessible(true);
        return constructor.newInstance(id, name);
    }

    private static final class Fixture {
        final CampaignWorld world = allocate(CampaignWorld.class);
        final WorldMap map = allocate(WorldMap.class);
        final StrategicScreen screen = allocate(StrategicScreen.class);
        final Empire player = empire(1, "Attacker");
        final Empire defender = empire(2, "Defender");
        final City home = new City(1, 10, 10, "Home", false, 10, null, 0);
        final City town = new City(2, 20, 10, "Last town", true, 20, null, 0);
        final Fleet fleet = new Fleet(home, map);
        final Airship ship = allocate(Airship.class);
        Runnable previousClick;

        Fixture() throws Exception {
            set(world, "map", map);
            set(screen, "w", world);
            set(map, "toggles", EnumSet.of(ConquestToggle.REPUTATION));
            map.size = allocate(MapSize.class);
            set(map.size, "empires", 2);
            map.lang = Locale.ENGLISH;
            map.water = new boolean[32][32];
            map.roads = new boolean[32][32];
            map.cityOwnership = new int[32][32];
            for (int x = home.x; x <= town.x; x++) {
                map.roads[home.y][x] = true;
                map.cityOwnership[home.y][x] = x < 15 ? home.id : town.id;
            }
            set(map, "relationships", new TreeMap<>());
            map.empires = new ArrayList<>(Arrays.asList(player, defender));
            map.nests = new ArrayList<>();
            map.heroes = new ArrayList<>();
            map.commandLog = new ArrayList<>();
            world.player = player;
            player.playerControlled = true;
            player.setMoney(100);
            player.cities.add(home);
            defender.cities.add(town);
            home.originalEmpire = player;
            town.originalEmpire = defender;
            player.getFleets().add(fleet);
            ship.type = allocate(ShipType.class);
            set(ship.type, "mobile", true);
            ship.modules = new ArrayList<>();
            ship.tiles = new ArrayList<>();
            town.ground = allocate(LandFormation.class);
            town.ground.setY(1000);
            set(town.ground, "grid", new LandBlockType[1][400]);
            home.ground = town.ground;
            set(ship, "frontDrag", 1.0);
            for (Class<?> parent = Airship.class; parent != Object.class; parent = parent.getSuperclass()) {
                for (Field field : parent.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) continue;
                    Class<?> type = field.getType();
                    if (type == ArrayList.class || type == HashMap.class || type == HashSet.class
                            || type == LinkedList.class || type == BonusSet.class) {
                        field.setAccessible(true);
                        if (field.get(ship) == null) field.set(ship, type.newInstance());
                    }
                }
            }
            ship.usedAbilities = EnumSet.noneOf(HeroType.CombatAbility.class);
            ship.setX(500);
            ship.setY(100);
            ship.owner = player.getRef();
            fleet.actives.add(ship);
            prepareBattle();
        }

        void attackAgain() throws Exception {
            assert fleet.travelTo(home, map, false);
            travel();
            assert fleet.travelTo(town, map, false);
            travel();
            assert fleet.location == town;
            prepareBattle();
        }

        void travel() {
            for (int i = 0; i < 2000 && fleet.inTransit(); i++) {
                assert !fleet.tick(100, player, map);
            }
            assert fleet.destination == null && !fleet.inTransit() : fleet.location + " " + fleet.destination + " " + fleet.inTransit();
        }

        void prepareBattle() throws Exception {
            fleet.location = town;
            fleet.sx = town.x;
            fleet.sy = town.y;
            CombatInfo info = allocate(CombatInfo.class);
            info.immediatePostCombatDone = true;
            info.attackingFleets = new ArrayList<>(Collections.singletonList(fleet));
            info.defendingFleets = new ArrayList<>();
            info.defendingLoc = town;
            info.nearLoc = home;
            info.combat = allocate(Combat.class);
            info.combat.landFormations = new ArrayList<>();
            Combat.Side attackers = allocate(Combat.Side.class);
            Combat.Side defenders = allocate(Combat.Side.class);
            for (Combat.Side side : Arrays.asList(attackers, defenders)) {
                side.ships = new ArrayList<>();
                side.reserve = new ArrayList<>();
                side.originalComposition = new ArrayList<>();
            }
            attackers.ships.add(ship);
            defenders.surrendered = true;
            info.combat.sides = new ArrayList<>(Arrays.asList(attackers, defenders));
            world.combatInfo = info;
        }

        void victory(String method, int damage) throws Exception {
            if (previousClick == null) town.setEconomicDamage(damage);
            assert town.getEconomicDamage() == damage;
            int money = player.getMoney();
            int before = player.getReputation();
            screen.postCombat();
            assert Raid.waiting(world) && world.combatInfo == null;
            assert map.owner(town) == defender && map.empires.contains(defender);
            assert screen.modalUp() && !world.tick(1000, screen);
            screen.save();
            screen.saveAs();
            if (previousClick != null) {
                previousClick.run();
                assert Raid.waiting(world) && player.getMoney() == money;
            }
            assert Raid.show(screen) && screen.menuCity == town;
            Panel panel = new Panel();
            set(screen, "takeoverScrollBar", panel);
            set(screen, "cityDetail", new CityDetail(screen));
            DrawProbe probe = allocate(DrawProbe.class);
            probe.state = new MyDraw.State();
            java.lang.reflect.Method render = StrategicScreen.class.getDeclaredMethod("renderCityMenu",
                    MyDraw.class, ScreenMode.class, Hooks.class, Pt.class);
            render.setAccessible(true);
            render.invoke(screen, probe, new ScreenMode(1920, 1080, false), null, new Pt(0, 0));
            List<TakeoverMethod> methods = panel.methods;
            assert methods.size() == 4 && methods.get(3).name.equals("RAID");
            assert probe.buttons.size() == 4 && probe.raidImage && probe.victoryHeading;
            assert methods.get(3).getName().equals("Raid");
            assert probe.description.contains("Income from raid: $" + Raid.payout(20, damage));
            assert probe.description.contains("20 unrest, lingering for 5 months") : probe.description;
            assert probe.description.contains("Devastation: " + Math.min(2, 5 - damage));
            if (damage == 0) assert !probe.description.contains("reduces the loot");
            else if (damage < 5) assert probe.description.contains("reduces the loot by " + 20 * damage + "% ($" + (240 - Raid.payout(20, damage)));
            else assert probe.description.contains("already utterly devastated") && probe.description.contains("Devastation: 0");
            assert TakeoverMethod.getAvailable(player.bonuses).size() == 3;
            TakeoverOptionsAdapter adapter = panel.adapter;
            assert Raid.defender(town, adapter) == defender;
            TakeoverMethod selected = methods.stream().filter(m -> m.name.equals(method)).findFirst().get();
            int loot = Raid.payout(20, damage);
            if (method.equals("RAID")) {
                assert selected.getDescription(map.toggles, town, player, defender, map).contains("Income from raid: $" + loot);
            }
            Runnable click = probe.buttons.get(methods.indexOf(selected));
            click.run();
            int after = player.getReputation();
            click.run();
            assert player.getReputation() == after;
            previousClick = click;
            assert Raid.pending(world) == null && world.combatInfo == null;
            assert screen.combatOutcome != null && screen.menuCity == null;
            if (method.equals("RAID")) {
                assert map.owner(town) == defender && map.empires.contains(defender);
                assert defender.cities.size() == 1 && !defender.hasLostTerritory;
                assert town.takeoverMethod == null && !town.takeoverNeeded;
                assert player.getMoney() == money + loot && player.getReputation() == before - 2;
                assert town.getEconomicDamage() == Math.min(5, damage + 2);
                assert town.postRaidCooldown == 56000 && town.postRaidCooldownInitial == 56000;
                int unrest = town.unrest(map, null, false);
                town.postRaidCooldown = 0;
                assert unrest == town.unrest(map, null, false) + 20 : unrest + " vs " + town.unrest(map, null, false);
                town.postRaidCooldown = 56000;
                assert fleet.location == town && fleet.destination == null && !fleet.inTransit() : fleet.location + " " + fleet.destination + " " + fleet.inTransit();
                assert !fleet.fleeDestinationNeeded && fleet.actives.contains(ship);
                fleet.changeSupply(-fleet.supply());
                assert !fleet.tick(5600, player, map);
                assert fleet.supply() > 0;
                assert fleet.raidHolding;
                fleet.actives.clear();
                JSONObject saved = new JSONObject(fleet.toJSON(map, null).toString());
                Fleet restored = new Fleet(saved, map, null, player.bonuses);
                restored.finish(saved, map);
                assert restored.raidHolding && restored.location == town;
                assert restored.supply() == fleet.supply();
                fleet.actives.add(ship);
                restored.actives.add(ship);
                player.getFleets().remove(fleet);
                player.getFleets().add(restored);
                map.getRelationship(player, defender).level = Relationship.Level.WAR;
                Fleet enemy = new Fleet(town, map);
                enemy.actives.add(ship);
                defender.getFleets().add(enemy);
                assert restored.canFight() && enemy.canFight();
                assert map.getNextCombat(null, world) == null;
                defender.getFleets().remove(enemy);
                player.getFleets().remove(restored);
                player.getFleets().add(fleet);
                Fleet reinforcement = new Fleet(town, map);
                reinforcement.actives.add(ship);
                player.getFleets().add(reinforcement);
                assert Raid.holding(map, player, reinforcement);
                player.getFleets().remove(reinforcement);
                assert fleet.actives.contains(ship) && world.combatInfo == null;
            } else {
                assert map.owner(town) == player && !map.empires.contains(defender);
                assert defender.cities.isEmpty() && town.previousOwner == defender;
                assert town.takeoverMethod == selected && !town.takeoverNeeded;
                assert town.getEconomicDamage() == damage && player.getMoney() == 100;
                assert town.postRaidCooldown == 0;
            }
            System.out.println("Last town " + method + " at devastation " + damage + " passed.");
        }
    }

    // Keep the native panel and adapter. Replace only graphics and the native clip surface.
    private static final class Panel extends ScrollBar {
        List<TakeoverMethod> methods;
        TakeoverOptionsAdapter adapter;

        @Override public <T> void drawNaked(MyDraw draw, int x, int y, int width, int height,
                List<T> items, ScrollElementAdapter<T> renderer) {
            adapter = (TakeoverOptionsAdapter) renderer;
            methods = new ArrayList<>();
            for (T item : items) {
                methods.add((TakeoverMethod) item);
                int cardHeight = renderer.getHeight(item, draw, width);
                assert cardHeight > 0;
                renderer.draw(item, draw, x, y, width);
                y += cardHeight;
            }
        }
    }

    private static final class DrawProbe extends MyDraw {
        List<Runnable> buttons;
        boolean raidImage, victoryHeading;
        String description;
        DrawProbe() { super(null, null, null); }
        @Override public int bw(String text, String key) { return 100; }
        @Override public int bw(String text) { return 100; }
        @Override public void drawRightSideWindow(ScreenMode mode, int width, int top) {}
        @Override public Draw hook(double x, double y, double w, double h, Hook hook) { return this; }
        @Override public void drawPanelBorder(int x, int y, int w, int h) {}
        @Override public void highlight(String key, AirshipGame game, int x, int y, int w, int h) {}
        @Override public Draw blit(Img img, double x, double y, double w, double h) {
            if (img.src.equals("takeover_RAID")) {
                raidImage = true;
                assert Test.class.getResource("/com/zarkonnen/airships/images/takeover_RAID.png") != null;
            }
            return this;
        }
        @Override public Draw text(String text, Fount font, double x, double y) {
            if (text.equals("Victory at Last town")) victoryHeading = true;
            return this;
        }
        @Override public Pt textSize(String text, Fount font) { return new Pt(50, 20); }
        @Override public Draw text(String text, Fount font, double x, double y, int width) {
            description = text;
            return this;
        }
        @Override public Rect textSize(String text, Fount font, double x, double y, int width) {
            return new Rect(x, y, width, 100);
        }
        @Override public void button(int x, int y, int width, String text, Runnable click) {
            if (buttons == null) buttons = new ArrayList<>();
            buttons.add(click);
        }
    }
}

