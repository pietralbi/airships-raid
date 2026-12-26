package raid;

import com.zarkonnen.airships.*;
import com.zarkonnen.catengine.Input;
import com.zarkonnen.catengine.util.ScreenMode;
import com.zarkonnen.catengine.util.Utils.Pair;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;

/** One suspended player victory. CampaignWorld owns this transient state. */
public final class Raid {
    public interface Campaign {
        Raid raidPending();
        void raidPending(Raid pending);
    }

    public interface Income {
        int raidIncome(WorldMap map, StringBuilder details);
    }

    private static final AtomicInteger nextTicket = new AtomicInteger();
    private static final String TICKET = "raidVictory";
    private static final String METHOD = "RAID";
    private final int ticket = nextTicket.incrementAndGet();
    private final CampaignWorld world;
    private final CombatInfo battle;
    private final Empire defender;
    private final int damage;
    private final int loot;
    private final int monthlyIncome;
    private final int unrest;
    private final int unrestDuration;
    private final int reputation;
    private final TakeoverMethod option;
    private StrategicScreen screen;
    public boolean resolving;
    public boolean raiding;

    // Live locals at the conquest decision in CampaignWorld.postCombat.
    public final boolean uncontested, attackerWon, defenderWon, intercept;
    public final ArrayList<?> attackers, defenders, lostShips;
    public final double x, y;
    private boolean hasAttackers;
    public final City city;
    public final Pair<?, ?> claim;
    public final Empire victor;

    private Raid(CampaignWorld world, boolean uncontested, boolean attackerWon,
                 boolean defenderWon, boolean intercept, ArrayList<?> attackers,
                 ArrayList<?> defenders, double x, double y, ArrayList<?> lostShips,
                 City city, Pair<?, ?> claim, Empire victor) {
        this.world = world;
        this.uncontested = uncontested;
        this.attackerWon = attackerWon;
        this.defenderWon = defenderWon;
        this.intercept = intercept;
        this.attackers = attackers;
        this.defenders = defenders;
        this.x = x;
        this.y = y;
        this.lostShips = lostShips;
        this.city = city;
        this.claim = claim;
        this.victor = victor;
        battle = world.combatInfo;
        defender = world.map.owner(city);
        unrest = EmpireStat.POST_RAID_UNREST.get(defender.bonuses);
        unrestDuration = EmpireStat.POST_RAID_UNREST_TIME.get(defender.bonuses);
        damage = city.getEconomicDamage();
        monthlyIncome = Math.max(0, ((Income) city).raidIncome(world.map, null));
        loot = (int) Math.min(payout(monthlyIncome, damage),
                (long) Integer.MAX_VALUE - victor.getMoney());
        reputation = world.has(ConquestToggle.REPUTATION) ? -Math.min(2, victor.getReputation()) : 0;
        option = new Option();
        for (Fleet fleet : battle.attackingFleets) {
            if (world.map.owner(fleet) == victor && !fleet.getAllShips().isEmpty()) {
                hasAttackers = true;
            }
        }
    }

    public static int payout(int monthly, int damage) {
        int remaining = 5 - Math.min(5, Math.max(0, damage));
        return (int) Math.min(Integer.MAX_VALUE, 12L * Math.max(0, monthly) * remaining / 5);
    }

    public static boolean holding(WorldMap map, Empire empire, Fleet fleet) {
        if (fleet.raidHolding) return true;
        for (Fleet ally : map.getAllies(fleet.location, empire)) {
            if (ally.raidHolding) {
                fleet.raidHolding = true;
                return true;
            }
        }
        return false;
    }

    public static Raid pending(CampaignWorld world) {
        return ((Campaign) world).raidPending();
    }

    public static boolean waiting(CampaignWorld world) {
        Raid raid = pending(world);
        return raid != null && !raid.resolving;
    }

    public static boolean defer(CampaignWorld world, boolean uncontested, boolean attackerWon,
            boolean defenderWon, boolean intercept, ArrayList<?> attackers, ArrayList<?> defenders,
            double x, double y, ArrayList<?> lostShips, City city, Pair<?, ?> claim, Empire victor) {
        if (world.isMultiplayer() || world.mpServer != null || world.fakeMultiplayerForTesting
                || victor != world.player || victor == null || city.originalEmpire == victor
                || intercept || defenderWon || attackers.size() != 1 || attackers.get(0) != victor
                || world.map.owner(city) == null || world.map.owner(city) == victor) return false;
        Raid raid = new Raid(world, uncontested, attackerWon, defenderWon, intercept,
                attackers, defenders, x, y, lostShips, city, claim, victor);
        if (!raid.hasAttackers) return false;
        ((Campaign) world).raidPending(raid);
        world.combatInfo = null;
        return true;
    }

    public static boolean show(StrategicScreen screen) {
        Raid raid = pending(screen.w);
        if (raid == null || raid.resolving) return false;
        raid.screen = screen;
        screen.menuCity = raid.city;
        screen.showEmpireDetails = screen.showDiplomacy = screen.showHeroes = false;
        return true;
    }

    public static boolean input(StrategicScreen screen, Input input, ScrollBar bar, int width) {
        if (!show(screen)) return false;
        ScreenMode mode = input.mode();
        int top = MyDraw.TOP_BAR_H + MyDraw.WINDOW_INSET;
        bar.tick(input, mode.width - width, top, width,
                mode.height - MyDraw.TOP_BAR_H - 2 * MyDraw.WINDOW_INSET);
        return true;
    }

    public static boolean panel(StrategicScreen screen, City city) {
        Raid raid = pending(screen.w);
        return raid != null && raid.city == city && !raid.resolving;
    }

    public static ArrayList<TakeoverMethod> options(ArrayList<TakeoverMethod> methods,
                                                     StrategicScreen screen, City city) {
        if (panel(screen, city)) methods.add(pending(screen.w).option);
        return methods;
    }

    public static Empire defender(City city, TakeoverOptionsAdapter adapter) {
        Raid raid = pending(adapter.w);
        return raid != null && raid.city == city ? raid.defender : city.previousOwner;
    }

    public static String heading(String key, Object[] args, TakeoverOptionsAdapter adapter) {
        Raid raid = pending(adapter.w);
        if (raid != null && raid.city == adapter.c) return "Victory at " + adapter.c.getDisplayName();
        return Lang._t(key, args);
    }

    private final class Option extends TakeoverMethod {
        Option() {
            super(new JSONObject().put("name", METHOD));
        }

        @Override public String getName() {
            return "Raid";
        }

        @Override public String getDescription(EnumSet<ConquestToggle> toggles, City town,
                                                Empire player, Empire owner, WorldMap map) {
            String place = city.isTown ? "town" : "city";
            String result = "Your troops plunder the " + place + " and stay to resupply. "
                    + city.getDisplayName() + " remains under the control of " + defender.getName() + ".";
            if (damage >= 5) {
                result += "\n\nThe " + place + " is already utterly devastated. There is nothing left to plunder.";
            } else if (damage > 0) {
                result += "\n\nExisting devastation reduces the loot by " + 20 * damage
                        + "% ($" + (12L * monthlyIncome - loot) + ").";
            }
            result += "\n\nTime taken: Immediate"
                    + "\nIncome from raid: $" + loot
                    + "\nDevastation: " + (Math.min(5, damage + 2) - damage)
                    + "\n" + Raid.this.unrest + " unrest, lingering for " + WorldMap.describeTime(unrestDuration, defender.bonuses);
            if (toggles.contains(ConquestToggle.REPUTATION)) result += "\nReputation: " + reputation;
            return result + Hero.getStatChangeAppendix(player,
                    HeroEvent.takeover(player, city, TakeoverMethod.ofName("PILLAGE")), map, true);
        }
    }

    public static int ticket(TakeoverOptionsAdapter adapter) {
        Raid raid = pending(adapter.w);
        return raid != null && raid.city == adapter.c ? raid.ticket : 0;
    }

    public static void send(CampaignWorld world, JSONObject command, int ticket) {
        if (ticket != 0) command.put(TICKET, ticket);
        world.giveCommand(command);
    }

    /** True consumes the command. False allows the original takeover handler to run. */
    public static boolean choose(JSONObject command, CampaignWorld world) {
        Raid raid = pending(world);
        String method = command.getString("method");
        if (raid == null) return command.has(TICKET) || METHOD.equals(method);
        if (raid.resolving || command.optInt(TICKET, -1) != raid.ticket
                || command.getInt("city") != raid.city.id || world.map.owner(raid.city) != raid.defender) {
            return true;
        }
        boolean looting = METHOD.equals(method);
        if (!looting) {
            boolean available = false;
            for (TakeoverMethod option : TakeoverMethod.getAvailable(raid.victor.bonuses)) {
                if (option.name.equals(method)) available = true;
            }
            if (!available) return true;
        }
        raid.resolving = true;
        raid.raiding = looting;
        world.combatInfo = raid.battle;
        CombatOutcome outcome = world.postCombat(raid.uncontested);
        ((Campaign) world).raidPending(null);
        if (raid.screen != null) {
            raid.screen.combatOutcome = outcome;
            raid.screen.menuCity = null;
        }
        if (looting) {
            for (Fleet fleet : raid.battle.attackingFleets) {
                if (fleet.location == raid.city) fleet.raidHolding = true;
            }
            raid.victor.setMoney(raid.victor.getMoney() + raid.loot);
            raid.city.setEconomicDamage(raid.damage + 2);
            // Use the game's saved Recent Raid effect, including its normal expiry.
            raid.city.postRaidCooldown = raid.unrestDuration;
            raid.city.postRaidCooldownInitial = raid.unrestDuration;
            Hero.processHeroEvent(HeroEvent.takeover(raid.victor, raid.city,
                    TakeoverMethod.ofName("PILLAGE")), world.map);
            raid.victor.changeReputation(raid.reputation, world.map);
            raid.city.addMessage(raid.victor, MapLocation.MessageType.RAID,
                    raid.victor.getName() + " raided " + raid.city.getDisplayName() + " for $" + raid.loot);
        }
        return looting;
    }


}
