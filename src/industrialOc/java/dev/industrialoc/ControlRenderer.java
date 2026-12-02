package dev.industrialoc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import org.lwjgl.opengl.GL11;

/** Draws controls in block space, using the same coordinates as the panel hit tests. */
final class ControlRenderer<T extends ControlPeripheral> extends TileEntitySpecialRenderer<T> {
    private static final int INK = 0xF3F6F7, MUTED = 0xC4CCD0, SURFACE = 0x202326, WELL = 0x08090A;

    @Override public void render(T tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        var state = tile.getWorld().getBlockState(tile.getPos());
        if (!(state.getBlock() instanceof PanelIO) && !(state.getBlock() instanceof GaugeDisplay)) return;
        GaugeDisplay.Group group = tile instanceof GaugeDisplay.Port gauge ? gauge.group() : null;
        if (group != null && !group.anchor().equals(tile.getPos())) return;
        EnumFacing facing = state.getValue(FacingHardwareBlock.FACING);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + .5, y, z + .5);
        GlStateManager.rotate(-facing.getHorizontalAngle(), 0, 1, 0);
        GlStateManager.disableLighting();
        GlStateManager.disableCull();
        float oldLightX = OpenGlHelper.lastBrightnessX, oldLightY = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240, 240);
        try {
            if (tile instanceof PanelIO.Port panel && state.getBlock() instanceof PanelIO block) {
                GlStateManager.translate(-.5, block.console ? PanelIO.SLOPE_BASE : 0, block.console ? PanelIO.SLOPE_FRONT + .004 : -.31);
                if (block.console) GlStateManager.rotate(-45, 1, 0, 0);
                for (int i = 0; i < panel.modules; i++) {
                    GlStateManager.pushMatrix();
                    GlStateManager.translate(i - panel.modules / 2, 0, 0);
                    if (panel.modules == 1) drawModularPanel(panel);
                    else drawPanel(panel, i);
                    GlStateManager.popMatrix();
                }
            } else if (tile instanceof GaugeDisplay.Port gauge) {
                GlStateManager.translate(-.5, 0, .502);
                GlStateManager.scale(group.width(), group.height(), 1);
                if (gauge.bar) drawBar(gauge, group);
                else drawDial(gauge);
            }
        } finally {
            GlStateManager.enableTexture2D();
            GlStateManager.enableCull();
            GlStateManager.enableLighting();
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, oldLightX, oldLightY);
            GlStateManager.color(1, 1, 1, 1);
            GlStateManager.popMatrix();
        }
    }

    private static void drawModularPanel(PanelIO.Port panel) {
        BufferBuilder b = begin();
        rect(b, .025, .105, .975, .955, 0, 0x333638);
        rect(b, .05, .116, .95, .935, .001, WELL);
        rect(b, .083, .875, .917, .921, .002, WELL);
        for (var control : panel.controls()) {
            double x = control.left(), y = control.bottom(), w = control.width(), h = control.height();
            int i = control.index();
            rect(b, x, y, x + w, y + h, .002, 0x464B4E);
            rect(b, x, y - .05, x + w, y - .008, .002, 0xFFFFFF);
            switch (control.kind()) {
                case 0 -> rect(b, x + .019, y + .018, x + w - .019, y + h - .018, .003,
                        panel.buttons[i] > 0 ? 0xFFB772 : 0xAE5D35);
                case 1 -> {
                    double toggle = panel.levers[i] == 0 ? y + .04 : y + h - .04;
                    rect(b, x + w * .38, y + .025, x + w * .62, y + h - .025, .003, 0x22333E);
                    rect(b, x + w * .27, toggle - .023, x + w * .73, toggle + .023, .004,
                            panel.levers[i] == 0 ? 0xBAC6CA : 0x51C397);
                }
                case 2 -> {
                    double thumb = x + .025 + panel.sliders[i] * (w - .05) / 15;
                    rect(b, x + .023, y + h * .4, x + w - .023, y + h * .6, .003, 0x253944);
                    rect(b, thumb - .015, y + .009, thumb + .015, y + h - .009, .004, 0xEEF8F9);
                }
                case 3 -> rect(b, x + .023, y + .025, x + w - .023, y + h - .025, .003,
                        panel.lights[i] == 0 ? 0x35393C : panel.lights[i]);
            }
        }
        end();
        text(panel.texts[0], .5, .898, .79, .005, INK);
        for (var control : panel.controls())
            text(panel.label(control), control.left() + control.width() / 2, control.bottom() - .029,
                    control.width() - .014, .0044, 0x000000);
    }

    private static void drawPanel(PanelIO.Port panel, int module) {
        BufferBuilder b = begin();
        rect(b, .045, .065, .955, .935, 0, 0x334551);
        rect(b, .065, .09, .935, .91, .001, SURFACE);
        rect(b, .10, .73, .90, .87, .002, WELL);
        for (int i = 0; i < 4; i++) {
            double x = .26 + i * .16;
            int color = panel.lights[module * 4 + i];
            rect(b, x - .055, .103, x + .055, .154, .002, WELL);
            rect(b, x - .043, .114, x + .043, .143, .003, color == 0 ? 0x3C4B55 : color);
        }
        for (int i = 0; i < 2; i++) {
            double x = .22 + i * .24;
            rect(b, x - .09, .445, x + .09, .61, .002, WELL);
            rect(b, x - .072, .463, x + .072, .592, .003,
                    panel.buttons[module * 2 + i] > 0 ? 0xFCBE77 : 0xAA6844);
        }
        rect(b, .73, .41, .88, .65, .002, WELL);
        double lever = panel.levers[module] == 0 ? .46 : .60;
        line(b, .805, .53, .805, lever, .03, .003, MUTED);
        rect(b, .765, lever - .033, .845, lever + .033, .004, 0xE2B06A);
        rect(b, .10, .235, .90, .265, .002, WELL);
        double slider = .1 + panel.sliders[module] * .8 / 15;
        rect(b, .10, .239, slider, .261, .003, 0x63C6C4);
        rect(b, slider - .025, .207, slider + .025, .293, .004, INK);
        end();
        text(panel.texts[module], .5, .805, .76, .012, INK);
        text(Integer.toString(module * 2 + 1), .22, .529, .13, .009, 0xFFF1DC);
        text(Integer.toString(module * 2 + 2), .46, .529, .13, .009, 0xFFF1DC);
        text(Integer.toString(panel.sliders[module]), .5, .32, .2, .009, MUTED);
    }

    private static void drawDial(GaugeDisplay.Port gauge) {
        BufferBuilder b = begin();
        rect(b, 0, 0, 1, 1, 0, 0x343739);
        rect(b, .028, .028, .972, .972, .001, WELL);
        double centerY = .47;
        for (int i = 0; i < 48; i++) {
            double from = i * Math.PI / 24, to = (i + 1) * Math.PI / 24;
            line(b, .5 + .413 * Math.cos(from), centerY + .413 * Math.sin(from),
                    .5 + .413 * Math.cos(to), centerY + .413 * Math.sin(to), .016, .002, 0x8D959A);
        }
        for (int i = 0; gauge.configured && i <= 30; i++) {
            double angle = angle(gauge.startDegrees, gauge.finishDegrees, i / 30.0);
            double c = Math.cos(angle), s = Math.sin(angle);
            double inside = i % 6 == 0 ? .29 : .318;
            line(b, .5 + c * inside, centerY + s * inside, .5 + c * .36, centerY + s * .36,
                    i % 6 == 0 ? .012 : .007, .002, gauge.tickColor);
        }
        double angle = angle(gauge.startDegrees, gauge.finishDegrees, gauge.configured ? gauge.pointerFraction() : 0);
        needle(b, centerY, angle, gauge.color);
        rect(b, .478, centerY - .022, .522, centerY + .022, .005, INK);
        end();
        for (int i = 0; gauge.configured && i <= 5; i++) {
            double f = i / 5.0, a = angle(gauge.startDegrees, gauge.finishDegrees, f);
            if (i == 5 && Math.abs(gauge.finishDegrees - gauge.startDegrees) == 360) continue;
            text(gauge.scaleLabel(i), .5 + Math.cos(a) * .23, centerY + Math.sin(a) * .23, .2, .008, gauge.textColor);
        }
        text(gauge.label, .5, .93, .82, .012, gauge.textColor);
        if (gauge.configured) text(readout(gauge), .5, .068, .72, .013, gauge.textColor);
    }

    static double angle(double start, double finish, double fraction) {
        return Math.toRadians(-90 - (start + (finish - start) * fraction));
    }

    private static void needle(BufferBuilder b, double y, double angle, int color) {
        double c = Math.cos(angle), s = Math.sin(angle);
        double tipX = .5 + c * .288, tipY = y + s * .288;
        vertex(b, .5 - s * .0105, y + c * .0105, .004, color);
        vertex(b, tipX - s * .001, tipY + c * .001, .004, color);
        vertex(b, tipX + s * .001, tipY - c * .001, .004, color);
        vertex(b, .5 + s * .0105, y - c * .0105, .004, color);
    }

    private static void drawBar(GaugeDisplay.Port gauge, GaugeDisplay.Group group) {
        BufferBuilder b = begin();
        rect(b, 0, 0, 1, 1, 0, 0x343739);
        double ix = .027 / group.width(), iy = .027 / group.height();
        rect(b, ix, iy, 1 - ix, 1 - iy, .001, WELL);
        boolean vertical = gauge.isVertical();
        double margin = .082 / (vertical ? group.height() : group.width());
        if (gauge.configured) {
            double end = margin + (1 - 2 * margin) * gauge.fraction();
            int divisions = Math.min(80, 10 * (vertical ? group.height() : group.width()));
            if (vertical) {
                rect(b, .13, margin, .46, 1 - margin, .002, SURFACE);
                rect(b, .15, margin, .44, end, .003, gauge.color);
            } else {
                rect(b, margin, .42, 1 - margin, .65, .002, SURFACE);
                rect(b, margin, .44, end, .63, .003, gauge.color);
            }
            for (int i = 0; i <= divisions; i++) {
                double at = margin + (1 - 2 * margin) * i / divisions;
                double length = i % 5 == 0 ? .057 : .03;
                if (vertical) rect(b, .48, at - iy * .12, .48 + length, at + iy * .12, .004, gauge.tickColor);
                else rect(b, at - ix * .12, .39 - length, at + ix * .12, .39, .004, gauge.tickColor);
            }
        }
        end();
        if (!gauge.configured) return;
        GlStateManager.scale(1.0 / group.width(), 1.0 / group.height(), 1);
        if (vertical) {
            text(gauge.label, .74, group.height() * .67, .46, .012, gauge.textColor);
            text(readout(gauge), .75, group.height() / 2.0, .40, .012, gauge.textColor);
            text(gauge.scaleLabel(5), .75, group.height() - .105, .40, .009, gauge.textColor);
            text(gauge.scaleLabel(0), .675, .105, .46, .009, gauge.textColor);
        } else {
            text(gauge.label, group.width() / 2.0, .81, .86, .014, gauge.textColor);
            text(readout(gauge), group.width() / 2.0, .19, .86, .017, gauge.textColor);
            text(gauge.scaleLabel(0), .23, .15, .36, .01, gauge.textColor);
            text(gauge.scaleLabel(5), group.width() - .23, .15, .36, .01, gauge.textColor);
        }
    }

    private static String readout(GaugeDisplay.Port gauge) {
        return gauge.valueLabel() + (gauge.unit.isEmpty() ? "" : " " + gauge.unit);
    }

    private static BufferBuilder begin() {
        GlStateManager.disableTexture2D();
        BufferBuilder buffer = Tessellator.getInstance().getBuffer();
        buffer.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        return buffer;
    }

    private static void end() {
        Tessellator.getInstance().draw();
        GlStateManager.enableTexture2D();
    }

    private static void vertex(BufferBuilder b, double x, double y, double z, int c) {
        b.pos(x, y, z).color((c >> 16) & 255, (c >> 8) & 255, c & 255, 255).endVertex();
    }

    private static void rect(BufferBuilder b, double x0, double y0, double x1, double y1, double z, int c) {
        vertex(b, x0, y0, z, c); vertex(b, x1, y0, z, c);
        vertex(b, x1, y1, z, c); vertex(b, x0, y1, z, c);
    }

    private static void line(BufferBuilder b, double x0, double y0, double x1, double y1,
                             double width, double z, int color) {
        double h = width / (2 * Math.hypot(x1 - x0, y1 - y0));
        double dx = (y1 - y0) * h, dy = (x0 - x1) * h;
        vertex(b, x0 + dx, y0 + dy, z, color); vertex(b, x1 + dx, y1 + dy, z, color);
        vertex(b, x1 - dx, y1 - dy, z, color); vertex(b, x0 - dx, y0 - dy, z, color);
    }

    private static void text(String text, double x, double y, double maxWidth, double scale, int color) {
        if (text.isEmpty()) return;
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        int width = font.getStringWidth(text);
        scale = Math.min(scale, maxWidth / Math.max(1, width));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, .009);
        GlStateManager.scale(scale, -scale, scale);
        font.drawString(text, -width / 2, -font.FONT_HEIGHT / 2, color);
        GlStateManager.popMatrix();
    }
}
