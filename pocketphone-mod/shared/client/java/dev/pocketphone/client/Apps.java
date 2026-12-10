package dev.pocketphone.client;

import java.util.List;
import java.util.function.IntSupplier;

/** Apps that live in their own files ({@link MiniApp}). They appear on the home screen after the built-in ones. */
public final class Apps {
    public record Entry(String label, String glyph, int color, MiniApp app, IntSupplier badge) {}

    private static final IntSupplier NONE = () -> 0;

    public static final NetherCalcApp NETHER = new NetherCalcApp();
    public static final WeatherApp WEATHER = new WeatherApp();
    public static final NotesApp NOTES = new NotesApp();
    public static final MusicApp MUSIC = new MusicApp();
    public static final StatsApp STATS = new StatsApp();
    public static final PlacesApp PLACES = new PlacesApp(false);
    public static final PlacesApp DEATHS = new PlacesApp(true);
    public static final GroupsApp GROUPS = new GroupsApp();
    public static final GamesApp GAMES = new GamesApp();
    public static final RingtoneApp RINGTONE = new RingtoneApp();
    public static final ThemeApp THEMES = new ThemeApp();
    public static final StoriesApp STORIES = new StoriesApp();
    public static final TradeApp TRADE = new TradeApp();
    public static final BrowserApp BROWSER = new BrowserApp();
    public static final SwarmApp SWARM = new SwarmApp();
    public static final IntrosApp INTROS = new IntrosApp();
    public static final BuilderApp BUILDER = new BuilderApp();
    public static final VisualsApp VISUALS = new VisualsApp();
    public static final ToysApp TOYS = new ToysApp();
    public static final CalcApp CALC = new CalcApp();
    public static final ClockApp CLOCK = new ClockApp();
    public static final CompassApp COMPASS = new CompassApp();
    public static final DiceApp DICE = new DiceApp();
    public static final XpApp XP = new XpApp();
    public static final TodoApp TODO = new TodoApp();
    public static final ServerApp SERVER = new ServerApp();
    public static final StacksApp STACKS = new StacksApp();

    public static final List<Entry> ALL = withSwarm(
            new Entry("Browser", "◍", 0xFF0A84FF, BROWSER, NONE),
            new Entry("Intros", "☄", 0xFFFF2D55, INTROS, NONE),
            new Entry("Builder", "▦", 0xFF00B894, BUILDER, NONE),
            new Entry("Visuals", "✦", 0xFFAF52DE, VISUALS, NONE),
            new Entry("Toys", "✸", 0xFFFF9500, TOYS, NONE),
            new Entry("Stories", "◎", 0xFFFF2D55, STORIES, Stories::unseen),
            new Entry("Trade", "⇆", 0xFF00A86B, TRADE, Trades::unseen),
            new Entry("Groups", "☷", 0xFF0A84FF, GROUPS, Groups::unread),
            new Entry("Nether", "⇄", 0xFFB71C1C, NETHER, NONE),
            new Entry("Weather", "☀", 0xFF29B6F6, WEATHER, NONE),
            new Entry("Notes", "✎", 0xFFFFCA28, NOTES, NONE),
            new Entry("Music", "♫", 0xFFFF2D55, MUSIC, NONE),
            new Entry("Homes", "⌂", 0xFF34C759, PLACES, () -> Places.unseenShared),
            new Entry("Deaths", "☠", 0xFF5E5E66, DEATHS, NONE),
            new Entry("Games", "▶", 0xFF7C4DFF, GAMES, NONE),
            new Entry("Ringtones", "♬", 0xFF8D6E63, RINGTONE, NONE),
            new Entry("Themes", "◐", 0xFF00C7BE, THEMES, NONE),
            new Entry("Stats", "★", 0xFF5856D6, STATS, NONE),
            new Entry("Calculator", "±", 0xFFFF9F0A, CALC, NONE),
            new Entry("Clock", "◷", 0xFF1C1C1E, CLOCK, NONE),
            new Entry("Compass", "✧", 0xFFFF453A, COMPASS, NONE),
            new Entry("Dice", "⚄", 0xFF34C759, DICE, NONE),
            new Entry("XP", "✪", 0xFF7CB342, XP, NONE),
            new Entry("To-do", "☑", 0xFF0A84FF, TODO, NONE),
            new Entry("Server", "⌬", 0xFF5E5CE6, SERVER, NONE),
            new Entry("Stacks", "▤", 0xFF8D6E63, STACKS, NONE));

    /** The Swarm app only shows up when the SwarmBots mod is installed. */
    private static List<Entry> withSwarm(Entry... entries) {
        List<Entry> l = new java.util.ArrayList<>(List.of(entries));
        if (Swarm.installed()) l.add(1, new Entry("Swarm", "⚑", 0xFFFF9500, SWARM, () -> 0));
        return List.copyOf(l);
    }

    private Apps() {}
}
