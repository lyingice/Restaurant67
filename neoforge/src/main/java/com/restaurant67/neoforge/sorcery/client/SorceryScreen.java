package com.restaurant67.neoforge.sorcery.client;

import com.restaurant67.neoforge.sorcery.SorceryPlayerData;
import com.restaurant67.neoforge.sorcery.network.SorceryActionPacket;
import com.restaurant67.neoforge.sorcery.network.SorceryContextPacket;
import com.restaurant67.neoforge.sorcery.network.SorceryNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 奇异法术菜单（§E）：坐标输入(EditBox) + 维度循环按钮 + 传送门/坐标保存
 * + 加速消化 + 普通领域展开（封闭/开放）；站台情境下额外显示专属选项。
 * 所有动作通过 SorceryNetwork 发往服务端执行。
 */
public class SorceryScreen extends Screen {

    /** 维度循环列表（含肠道/站台 pocket 维度；未注册时服务端会提示维度不存在）。 */
    private static final String[] DIMENSIONS = {
            "minecraft:overworld", "minecraft:the_nether", "minecraft:the_end",
            "restaurant67:intestine", "restaurant67:station"
    };
    /** GUI 最多展示的坐标备选行数。 */
    private static final int MAX_SHOWN_POS = 3;
    /** 行距（像素）。 */
    private static final int ROW = 20;
    /** 面板宽度（像素）。 */
    private static final int PANEL_W = 210;

    private SorceryContextPacket context;
    private int dimIndex;
    private Button dimButton;
    private EditBox xBox;
    private EditBox yBox;
    private EditBox zBox;
    private EditBox nameBox;
    private EditBox floorBox;
    private int topY;
    private int bottomY;

    public SorceryScreen(SorceryContextPacket context) {
        super(Component.translatable("screen.restaurant67.sorcery.title"));
        this.context = context;
    }

    /** 服务端刷新上下文（保存/删除坐标后）：重建控件。 */
    public void refreshContext(SorceryContextPacket packet) {
        this.context = packet;
        this.rebuildWidgets();
    }

    @Override
    protected void init() {
        int left = this.width / 2 - PANEL_W / 2;
        int y = this.height / 2 - 108;
        this.topY = y;
        this.floorBox = null;

        // 坐标输入（X/Y/Z）
        this.xBox = new EditBox(this.font, left, y, 66, 18, Component.literal("X"));
        this.xBox.setMaxLength(12);
        this.xBox.setFilter(SorceryScreen::isNumberText);
        this.xBox.setValue("0");
        this.addRenderableWidget(this.xBox);
        this.yBox = new EditBox(this.font, left + 72, y, 66, 18, Component.literal("Y"));
        this.yBox.setMaxLength(12);
        this.yBox.setFilter(SorceryScreen::isNumberText);
        this.yBox.setValue("64");
        this.addRenderableWidget(this.yBox);
        this.zBox = new EditBox(this.font, left + 144, y, 66, 18, Component.literal("Z"));
        this.zBox.setMaxLength(12);
        this.zBox.setFilter(SorceryScreen::isNumberText);
        this.zBox.setValue("0");
        this.addRenderableWidget(this.zBox);
        y += ROW + 2;

        // 维度循环按钮
        this.dimButton = Button.builder(this.dimensionLabel(), button -> {
            this.dimIndex = (this.dimIndex + 1) % DIMENSIONS.length;
            button.setMessage(this.dimensionLabel());
        }).bounds(left, y, PANEL_W, 18).build();
        this.addRenderableWidget(this.dimButton);
        y += ROW;

        // 开启传送门（存在 5 秒，冷却 60 秒）
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.restaurant67.sorcery.open_portal"),
                button -> this.send(SorceryActionPacket.OPEN_PORTAL))
                .bounds(left, y, PANEL_W, 18).build());
        y += ROW;

        // 坐标备选：命名 + 保存
        this.nameBox = new EditBox(this.font, left, y, 124, 18,
                Component.translatable("gui.restaurant67.sorcery.save_pos"));
        this.nameBox.setMaxLength(16);
        this.addRenderableWidget(this.nameBox);
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.restaurant67.sorcery.save_pos"),
                button -> this.send(SorceryActionPacket.SAVE_POS))
                .bounds(left + 130, y, 80, 18).build());
        y += ROW;

        // 已保存坐标：点击回填输入框；× 删除
        List<SorceryPlayerData.SavedPos> positions = this.context.positions();
        int shown = Math.min(positions.size(), MAX_SHOWN_POS);
        for (int i = 0; i < shown; i++) {
            SorceryPlayerData.SavedPos pos = positions.get(i);
            this.addRenderableWidget(Button.builder(
                    Component.literal(pos.name() + "  " + shortDim(pos.dimension())
                            + " (" + (int) pos.x() + ", " + (int) pos.y() + ", " + (int) pos.z() + ")"),
                    button -> this.fillFrom(pos))
                    .bounds(left, y, PANEL_W - 30, 18).build());
            this.addRenderableWidget(Button.builder(Component.literal("\u00d7"),
                    button -> SorceryNetwork.sendToServer(new SorceryActionPacket(
                            SorceryActionPacket.DELETE_POS, 0, 0, 0,
                            pos.dimension(), pos.name(), 0)))
                    .bounds(left + PANEL_W - 26, y, 26, 18).build());
            y += ROW;
        }

        // 加速消化系统（与物品普通右键等价）
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.restaurant67.sorcery.digest"),
                button -> this.send(SorceryActionPacket.DIGEST))
                .bounds(left, y, PANEL_W, 18).build());
        y += ROW;

        // 普通领域展开：封闭 / 开放（必中仅加速消化系统）
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.restaurant67.sorcery.deploy_closed"),
                button -> this.send(SorceryActionPacket.DEPLOY_CLOSED))
                .bounds(left, y, 102, 18).build());
        this.addRenderableWidget(Button.builder(
                Component.translatable("gui.restaurant67.sorcery.deploy_open"),
                button -> this.send(SorceryActionPacket.DEPLOY_OPEN))
                .bounds(left + 108, y, 102, 18).build());
        y += ROW;

        // 站台专属选项（仅 station 维度/领域内显示）
        if (this.context.inStation()) {
            this.floorBox = new EditBox(this.font, left, y, 60, 18, Component.literal("1"));
            this.floorBox.setMaxLength(3);
            this.floorBox.setFilter(s -> s.matches("[0-9]*"));
            this.floorBox.setValue("1");
            this.addRenderableWidget(this.floorBox);
            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.restaurant67.sorcery.station_floor"),
                    button -> this.send(SorceryActionPacket.STATION_FLOOR))
                    .bounds(left + 66, y, PANEL_W - 66, 18).build());
            y += ROW;
            this.addRenderableWidget(Button.builder(
                    Component.translatable("gui.restaurant67.sorcery.station_food"),
                    button -> this.send(SorceryActionPacket.STATION_FOOD))
                    .bounds(left, y, PANEL_W, 18).build());
            y += ROW;
        }
        this.bottomY = y;
    }

    /** 坐标输入过滤：允许负号与小数点的中间态。 */
    private static boolean isNumberText(String text) {
        return text.matches("-?[0-9]*\\.?[0-9]*");
    }

    private Component dimensionLabel() {
        return Component.translatable("gui.restaurant67.sorcery.dimension", DIMENSIONS[this.dimIndex]);
    }

    private static String shortDim(String dimension) {
        int idx = dimension.indexOf(':');
        return idx >= 0 ? dimension.substring(idx + 1) : dimension;
    }

    /** 点击坐标备选：回填输入框并切换维度按钮。 */
    private void fillFrom(SorceryPlayerData.SavedPos pos) {
        this.xBox.setValue(Double.toString(pos.x()));
        this.yBox.setValue(Double.toString(pos.y()));
        this.zBox.setValue(Double.toString(pos.z()));
        for (int i = 0; i < DIMENSIONS.length; i++) {
            if (DIMENSIONS[i].equals(pos.dimension())) {
                this.dimIndex = i;
                break;
            }
        }
        if (this.dimButton != null) {
            this.dimButton.setMessage(this.dimensionLabel());
        }
    }

    /** 组装并发送 GUI 动作包。 */
    private void send(int action) {
        double x = parse(this.xBox.getValue());
        double y = parse(this.yBox.getValue());
        double z = parse(this.zBox.getValue());
        int floor = 0;
        if (this.floorBox != null) {
            try {
                floor = Integer.parseInt(this.floorBox.getValue().trim());
            } catch (NumberFormatException ignored) {
                // 非法楼层按 0 处理，服务端占位逻辑会提示
            }
        }
        SorceryNetwork.sendToServer(new SorceryActionPacket(action, x, y, z,
                DIMENSIONS[this.dimIndex], this.nameBox.getValue(), floor));
    }

    private static double parse(String text) {
        try {
            return Double.parseDouble(text.trim());
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 1.21.1 的 renderBackground 带鼠标与 partialTick 参数
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        int left = this.width / 2 - PANEL_W / 2;
        graphics.drawCenteredString(this.font, this.title, this.width / 2, this.topY - 16, 0xFFFFFF);
        // 坐标轴标签
        graphics.drawString(this.font, "X", left + 2, this.topY - 10, 0xA0A0A0);
        graphics.drawString(this.font, "Y", left + 74, this.topY - 10, 0xA0A0A0);
        graphics.drawString(this.font, "Z", left + 146, this.topY - 10, 0xA0A0A0);
        // 底部提示与冷却（空间不足时省略，纯装饰）
        if (this.bottomY + 14 < this.height) {
            graphics.drawCenteredString(this.font,
                    Component.translatable("gui.restaurant67.sorcery.hint"),
                    this.width / 2, this.bottomY + 2, 0x808080);
            if (this.context.cooldownSeconds() > 0) {
                graphics.drawCenteredString(this.font,
                        Component.translatable("gui.restaurant67.sorcery.cooldown",
                                this.context.cooldownSeconds()),
                        this.width / 2, this.bottomY + 13, 0xFFAA00);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
