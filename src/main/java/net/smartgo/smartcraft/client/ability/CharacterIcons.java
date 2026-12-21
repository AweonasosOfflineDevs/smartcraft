package net.smartgo.smartcraft.client.ability;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Pixel-art icons of the character cards (CheemsFroger keeps its drawn hat, {@link ModerationUi#hat}):
 * Kannodi a cow face, Franco Astolfo's head and Exio Rushia's head, both Minecraft-style (hair and skin, no face).
 * Each grid is 10 x 11 pixels; '.' is transparent, every other letter a colour of its palette.
 */
public final class CharacterIcons {
    private CharacterIcons() {}

    private static final String[] COW = {
            "..........",
            "W........W",
            "wBBBBBBBBw",
            ".BBWWBBBB.",
            ".BWWWBBBB.",
            ".BKWBBKWB.",
            ".BBBBBBBB.",
            ".BNNNNNNB.",
            ".BNnNNnNB.",
            ".BNNNNNNB.",
            ".........."};
    private static final Map<Character, Integer> COW_COLORS = Map.of(
            'W', 0xE4E0D4, 'w', 0xB8B2A2, 'B', 0x4A3A2A, 'K', 0x111111, 'N', 0xC9B69A, 'n', 0x5A4535);

    /** Astolfo: pink hair with a darker shade, black bow on the right, a braid hanging on the left. */
    private static final String[] ASTOLFO = {
            "....hH....",
            "..HHHHHBB.",
            ".HHHHHHBbB",
            ".HHHHHHHH.",
            ".HHhHHhHHH",
            ".HSHSSHSHH",
            ".HSSSSSSHh",
            ".HSSSSSSHh",
            ".hSSSSSShH",
            "........hH",
            "........hH"};
    private static final Map<Character, Integer> ASTOLFO_COLORS = Map.of(
            'H', 0xF5A6CB, 'h', 0xD26A9F, 'B', 0x1C1C22, 'b', 0x3A3A44, 'S', 0xF6D7C3);

    /** Rushia: mint hair falling on both sides, white skull clip with a black outline on the left. */
    private static final String[] RUSHIA = {
            "..........",
            "..HHHHHH..",
            ".HHHHHHHH.",
            "BHHHHHHHHH",
            "bHhHHHhHHH",
            "HHSHSSHSHH",
            "HHSSSSSSHH",
            "HhSSSSSShH",
            "HhSSSSSShH",
            "Hh......hH",
            "Hh......hH"};
    private static final Map<Character, Integer> RUSHIA_COLORS = Map.of(
            'H', 0x7DE3CF, 'h', 0x3FA899, 'B', 0xF2F2EE, 'b', 0x26262C, 'S', 0xF6D7C3);

    public static void cow(GuiGraphics g, int x, int y, int size) { draw(g, COW, COW_COLORS, x, y, size); }
    public static void astolfo(GuiGraphics g, int x, int y, int size) { draw(g, ASTOLFO, ASTOLFO_COLORS, x, y, size); }
    public static void rushia(GuiGraphics g, int x, int y, int size) { draw(g, RUSHIA, RUSHIA_COLORS, x, y, size); }

    /** Draws a grid fitted (centred) in a size x size square at (x, y). */
    private static void draw(GuiGraphics g, String[] grid, Map<Character, Integer> colors, int x, int y, int size) {
        int rows = grid.length, cols = grid[0].length();
        float pixel = size / (float)Math.max(rows, cols);
        g.pose().pushPose();
        g.pose().translate(x + (size - cols * pixel) / 2, y + (size - rows * pixel) / 2, 0);
        g.pose().scale(pixel, pixel, 1);
        for (int row = 0; row < rows; row++)
            for (int col = 0; col < cols; col++) {
                Integer color = colors.get(grid[row].charAt(col));
                if (color != null) g.fill(col, row, col + 1, row + 1, 0xFF000000 | color);
            }
        g.pose().popPose();
    }
}
