package dev.industrialoc;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

final class ControlRenderer<T extends ControlPeripheral> implements BlockEntityRenderer<T> {
      @Override public void render(T block,float partial,com.mojang.blaze3d.vertex.PoseStack matrices, net.minecraft.client.renderer.MultiBufferSource source,int light,int overlay){
         var state=new MonitorState();MonitorState.pushWorld(matrices);
         try{render(block,0,0,0,partial,-1,1);}
         finally{MonitorState.popMatrix();state.restore();}
      }

   private static final int INK = 15988471;
   private static final int MUTED = 12897488;
   private static final int SURFACE = 2106150;
   private static final int WELL = 526602;

   public void render(T tile, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
      BlockState state = tile.getLevel().getBlockState(tile.getBlockPos());
      if (state.getBlock() instanceof PanelIO || state.getBlock() instanceof GaugeDisplay) {
         GaugeDisplay.Group group = tile instanceof GaugeDisplay.Port gauge ? gauge.group() : null;
         if (group == null || group.anchor().equals(tile.getBlockPos())) {
            Direction facing = (Direction)state.getValue(FacingHardwareBlock.FACING);
            MonitorState.pushMatrix();
            MonitorState.translate(x + 0.5, y, z + 0.5);
            MonitorState.rotate(-facing.toYRot(), 0.0F, 1.0F, 0.0F);
            
            com.mojang.blaze3d.systems.RenderSystem.disableCull();

            try {
               if (tile instanceof PanelIO.Port panel && state.getBlock() instanceof PanelIO block) {
                  MonitorState.translate(-0.5, block.console ? 0.13 : 0.0, block.console ? 0.494 : -0.31);
                  if (block.console) {
                     MonitorState.rotate(-45.0F, 1.0F, 0.0F, 0.0F);
                  }

                  for (int i = 0; i < panel.modules; i++) {
                     MonitorState.pushMatrix();
                     MonitorState.translate(i - panel.modules / 2, 0.0F, 0.0F);
                     if (panel.modules == 1) {
                        drawModularPanel(panel);
                     } else {
                        drawPanel(panel, i);
                     }

                     MonitorState.popMatrix();
                  }
               } else if (tile instanceof GaugeDisplay.Port gaugex) {
                  MonitorState.translate(-0.5, 0.0, 0.502);
                  MonitorState.scale(group.width(), group.height(), 1.0F);
                  if (gaugex.bar) {
                     drawBar(gaugex, group);
                  } else {
                     drawDial(gaugex);
                  }
               }
            } finally {
               
               com.mojang.blaze3d.systems.RenderSystem.enableCull();
               
               com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
               MonitorState.popMatrix();
            }
         }
      }
   }

   private static void drawModularPanel(PanelIO.Port panel) {
      BufferBuilder b = begin();
      rect(b, 0.025, 0.105, 0.975, 0.955, 0.0, 3356216);
      rect(b, 0.05, 0.116, 0.95, 0.935, 0.001, 526602);
      rect(b, 0.083, 0.875, 0.917, 0.921, 0.002, 526602);

      for (PanelIO.Port.Control control : panel.controls()) {
         double x = control.left();
         double y = control.bottom();
         double w = control.width();
         double h = control.height();
         int i = control.index();
         rect(b, x, y, x + w, y + h, 0.002, 4606798);
         rect(b, x, y - 0.05, x + w, y - 0.008, 0.002, 16777215);
         switch (control.kind()) {
            case 0:
               rect(b, x + 0.019, y + 0.018, x + w - 0.019, y + h - 0.018, 0.003, panel.buttons[i] > 0 ? 16758642 : 11427125);
               break;
            case 1:
               double toggle = panel.levers[i] == 0 ? y + 0.04 : y + h - 0.04;
               rect(b, x + w * 0.38, y + 0.025, x + w * 0.62, y + h - 0.025, 0.003, 2241342);
               rect(b, x + w * 0.27, toggle - 0.023, x + w * 0.73, toggle + 0.023, 0.004, panel.levers[i] == 0 ? 12240586 : 5358487);
               break;
            case 2:
               double thumb = x + 0.025 + panel.sliders[i] * (w - 0.05) / 15.0;
               rect(b, x + 0.023, y + h * 0.4, x + w - 0.023, y + h * 0.6, 0.003, 2439492);
               rect(b, thumb - 0.015, y + 0.009, thumb + 0.015, y + h - 0.009, 0.004, 15661305);
               break;
            case 3:
               rect(b, x + 0.023, y + 0.025, x + w - 0.023, y + h - 0.025, 0.003, panel.lights[i] == 0 ? 3488060 : panel.lights[i]);
         }
      }

      end();
      text(panel.texts[0], 0.5, 0.898, 0.79, 0.005, 15988471);

      for (PanelIO.Port.Control control : panel.controls()) {
         text(panel.label(control), control.left() + control.width() / 2.0, control.bottom() - 0.029, control.width() - 0.014, 0.0044, 0);
      }
   }

   private static void drawPanel(PanelIO.Port panel, int module) {
      BufferBuilder b = begin();
      rect(b, 0.045, 0.065, 0.955, 0.935, 0.0, 3360081);
      rect(b, 0.065, 0.09, 0.935, 0.91, 0.001, 2106150);
      rect(b, 0.1, 0.73, 0.9, 0.87, 0.002, 526602);

      for (int i = 0; i < 4; i++) {
         double x = 0.26 + i * 0.16;
         int color = panel.lights[module * 4 + i];
         rect(b, x - 0.055, 0.103, x + 0.055, 0.154, 0.002, 526602);
         rect(b, x - 0.043, 0.114, x + 0.043, 0.143, 0.003, color == 0 ? 3951445 : color);
      }

      for (int i = 0; i < 2; i++) {
         double x = 0.22 + i * 0.24;
         rect(b, x - 0.09, 0.445, x + 0.09, 0.61, 0.002, 526602);
         rect(b, x - 0.072, 0.463, x + 0.072, 0.592, 0.003, panel.buttons[module * 2 + i] > 0 ? 16563831 : 11167812);
      }

      rect(b, 0.73, 0.41, 0.88, 0.65, 0.002, 526602);
      double lever = panel.levers[module] == 0 ? 0.46 : 0.6;
      line(b, 0.805, 0.53, 0.805, lever, 0.03, 0.003, 12897488);
      rect(b, 0.765, lever - 0.033, 0.845, lever + 0.033, 0.004, 14856298);
      rect(b, 0.1, 0.235, 0.9, 0.265, 0.002, 526602);
      double slider = 0.1 + panel.sliders[module] * 0.8 / 15.0;
      rect(b, 0.1, 0.239, slider, 0.261, 0.003, 6538948);
      rect(b, slider - 0.025, 0.207, slider + 0.025, 0.293, 0.004, 15988471);
      end();
      text(panel.texts[module], 0.5, 0.805, 0.76, 0.012, 15988471);
      text(Integer.toString(module * 2 + 1), 0.22, 0.529, 0.13, 0.009, 16773596);
      text(Integer.toString(module * 2 + 2), 0.46, 0.529, 0.13, 0.009, 16773596);
      text(Integer.toString(panel.sliders[module]), 0.5, 0.32, 0.2, 0.009, 12897488);
   }

   private static void drawDial(GaugeDisplay.Port gauge) {
      BufferBuilder b = begin();
      rect(b, 0.0, 0.0, 1.0, 1.0, 0.0, 3422009);
      rect(b, 0.028, 0.028, 0.972, 0.972, 0.001, 526602);
      double centerY = 0.47;

      for (int i = 0; i < 48; i++) {
         double from = i * Math.PI / 24.0;
         double to = (i + 1) * Math.PI / 24.0;
         line(
            b,
            0.5 + 0.413 * Math.cos(from),
            centerY + 0.413 * Math.sin(from),
            0.5 + 0.413 * Math.cos(to),
            centerY + 0.413 * Math.sin(to),
            0.016,
            0.002,
            9278874
         );
      }

      for (int i = 0; gauge.configured && i <= 30; i++) {
         double angle = angle(gauge.startDegrees, gauge.finishDegrees, i / 30.0);
         double c = Math.cos(angle);
         double s = Math.sin(angle);
         double inside = i % 6 == 0 ? 0.29 : 0.318;
         line(b, 0.5 + c * inside, centerY + s * inside, 0.5 + c * 0.36, centerY + s * 0.36, i % 6 == 0 ? 0.012 : 0.007, 0.002, gauge.tickColor);
      }

      double angle = angle(gauge.startDegrees, gauge.finishDegrees, gauge.configured ? gauge.pointerFraction() : 0.0);
      needle(b, centerY, angle, gauge.color);
      rect(b, 0.478, centerY - 0.022, 0.522, centerY + 0.022, 0.005, 15988471);
      end();

      for (int i = 0; gauge.configured && i <= 5; i++) {
         double f = i / 5.0;
         double a = angle(gauge.startDegrees, gauge.finishDegrees, f);
         if (i != 5 || Math.abs(gauge.finishDegrees - gauge.startDegrees) != 360.0) {
            text(gauge.scaleLabel(i), 0.5 + Math.cos(a) * 0.23, centerY + Math.sin(a) * 0.23, 0.2, 0.008, gauge.textColor);
         }
      }

      text(gauge.label, 0.5, 0.93, 0.82, 0.012, gauge.textColor);
      if (gauge.configured) {
         text(readout(gauge), 0.5, 0.068, 0.72, 0.013, gauge.textColor);
      }
   }

   static double angle(double start, double finish, double fraction) {
      return Math.toRadians(-90.0 - (start + (finish - start) * fraction));
   }

   private static void needle(BufferBuilder b, double y, double angle, int color) {
      double c = Math.cos(angle);
      double s = Math.sin(angle);
      double tipX = 0.5 + c * 0.288;
      double tipY = y + s * 0.288;
      vertex(b, 0.5 - s * 0.0105, y + c * 0.0105, 0.004, color);
      vertex(b, tipX - s * 0.001, tipY + c * 0.001, 0.004, color);
      vertex(b, tipX + s * 0.001, tipY - c * 0.001, 0.004, color);
      vertex(b, 0.5 + s * 0.0105, y - c * 0.0105, 0.004, color);
   }

   private static void drawBar(GaugeDisplay.Port gauge, GaugeDisplay.Group group) {
      BufferBuilder b = begin();
      rect(b, 0.0, 0.0, 1.0, 1.0, 0.0, 3422009);
      double ix = 0.027 / group.width();
      double iy = 0.027 / group.height();
      rect(b, ix, iy, 1.0 - ix, 1.0 - iy, 0.001, 526602);
      boolean vertical = gauge.isVertical();
      double margin = 0.082 / (vertical ? group.height() : group.width());
      if (gauge.configured) {
         double end = margin + (1.0 - 2.0 * margin) * gauge.fraction();
         int divisions = Math.min(80, 10 * (vertical ? group.height() : group.width()));
         if (vertical) {
            rect(b, 0.13, margin, 0.46, 1.0 - margin, 0.002, 2106150);
            rect(b, 0.15, margin, 0.44, end, 0.003, gauge.color);
         } else {
            rect(b, margin, 0.42, 1.0 - margin, 0.65, 0.002, 2106150);
            rect(b, margin, 0.44, end, 0.63, 0.003, gauge.color);
         }

         for (int i = 0; i <= divisions; i++) {
            double at = margin + (1.0 - 2.0 * margin) * i / divisions;
            double length = i % 5 == 0 ? 0.057 : 0.03;
            if (vertical) {
               rect(b, 0.48, at - iy * 0.12, 0.48 + length, at + iy * 0.12, 0.004, gauge.tickColor);
            } else {
               rect(b, at - ix * 0.12, 0.39 - length, at + ix * 0.12, 0.39, 0.004, gauge.tickColor);
            }
         }
      }

      end();
      if (gauge.configured) {
         MonitorState.scale(1.0 / group.width(), 1.0 / group.height(), 1.0);
         if (vertical) {
            text(gauge.label, 0.74, group.height() * 0.67, 0.46, 0.012, gauge.textColor);
            text(readout(gauge), 0.75, group.height() / 2.0, 0.4, 0.012, gauge.textColor);
            text(gauge.scaleLabel(5), 0.75, group.height() - 0.105, 0.4, 0.009, gauge.textColor);
            text(gauge.scaleLabel(0), 0.675, 0.105, 0.46, 0.009, gauge.textColor);
         } else {
            text(gauge.label, group.width() / 2.0, 0.81, 0.86, 0.014, gauge.textColor);
            text(readout(gauge), group.width() / 2.0, 0.19, 0.86, 0.017, gauge.textColor);
            text(gauge.scaleLabel(0), 0.23, 0.15, 0.36, 0.01, gauge.textColor);
            text(gauge.scaleLabel(5), group.width() - 0.23, 0.15, 0.36, 0.01, gauge.textColor);
         }
      }
   }

   private static String readout(GaugeDisplay.Port gauge) {
      return gauge.valueLabel() + (gauge.unit.isEmpty() ? "" : " " + gauge.unit);
   }

   private static BufferBuilder begin() {
      
      BufferBuilder buffer = Tesselator.getInstance().getBuilder();
      com.mojang.blaze3d.systems.RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
      buffer.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
      return buffer;
   }

   private static void end() {
      Tesselator.getInstance().end();
      
   }

   private static void vertex(BufferBuilder b, double x, double y, double z, int c) {
      b.vertex(x, y, z).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, 255).endVertex();
   }

   private static void rect(BufferBuilder b, double x0, double y0, double x1, double y1, double z, int c) {
      vertex(b, x0, y0, z, c);
      vertex(b, x1, y0, z, c);
      vertex(b, x1, y1, z, c);
      vertex(b, x0, y1, z, c);
   }

   private static void line(BufferBuilder b, double x0, double y0, double x1, double y1, double width, double z, int color) {
      double h = width / (2.0 * Math.hypot(x1 - x0, y1 - y0));
      double dx = (y1 - y0) * h;
      double dy = (x0 - x1) * h;
      vertex(b, x0 + dx, y0 + dy, z, color);
      vertex(b, x1 + dx, y1 + dy, z, color);
      vertex(b, x1 - dx, y1 - dy, z, color);
      vertex(b, x0 - dx, y0 - dy, z, color);
   }

   private static void text(String text, double x, double y, double maxWidth, double scale, int color) {
      if (!text.isEmpty()) {
         Font font = Minecraft.getInstance().font;
         int width = font.width(text);
         scale = Math.min(scale, maxWidth / Math.max(1, width));
         MonitorState.pushMatrix();
         MonitorState.translate(x, y, 0.009);
         MonitorState.scale(scale, -scale, scale);
         MonitorState.text(text, -width / 2, -font.lineHeight / 2, color);
         MonitorState.popMatrix();
      }
   }
}
