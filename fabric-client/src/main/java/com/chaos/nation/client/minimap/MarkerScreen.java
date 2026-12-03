package com.chaos.nation.client.minimap;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

public final class MarkerScreen extends Screen {
    private final ClientWorldSession session;
    private final List<Marker> markers;
    private final BlockPos anchor;

    private TextFieldWidget nameField;
    private ButtonWidget previousButton;
    private ButtonWidget nextButton;
    private ButtonWidget renameButton;
    private ButtonWidget deleteButton;
    private ButtonWidget navButton;
    private int index;

    public MarkerScreen(ClientWorldSession session) {
        super(Text.translatable("screen.starrealm.markers"));
        this.session = session;
        this.markers = new ArrayList<>(session.markers().snapshot());
        MinecraftClient client = MinecraftClient.getInstance();
        this.anchor = client.player == null ? BlockPos.ORIGIN : client.player.getBlockPos();
        this.index = 0;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;

        this.nameField = new TextFieldWidget(
                this.textRenderer,
                centerX - 102,
                40,
                204,
                20,
                Text.translatable("screen.starrealm.name")
        );
        this.nameField.setMaxLength(32);
        this.nameField.setPlaceholder(Text.translatable("screen.starrealm.name"));
        this.addDrawableChild(this.nameField);
        this.setInitialFocus(this.nameField);

        ButtonWidget addButton = ButtonWidget.builder(
                        Text.translatable("screen.starrealm.add"),
                        button -> addMarker()
                )
                .position(centerX - 102, 66)
                .width(204)
                .build();
        this.addDrawableChild(addButton);

        this.previousButton = ButtonWidget.builder(
                        Text.translatable("screen.starrealm.previous"),
                        button -> moveSelection(-1)
                )
                .position(centerX - 102, 94)
                .width(98)
                .build();
        this.addDrawableChild(this.previousButton);

        this.nextButton = ButtonWidget.builder(
                        Text.translatable("screen.starrealm.next"),
                        button -> moveSelection(1)
                )
                .position(centerX + 4, 94)
                .width(98)
                .build();
        this.addDrawableChild(this.nextButton);

        this.renameButton = ButtonWidget.builder(
                        Text.translatable("screen.starrealm.rename"),
                        button -> renameCurrent()
                )
                .position(centerX - 102, 122)
                .width(98)
                .build();
        this.addDrawableChild(this.renameButton);

        this.deleteButton = ButtonWidget.builder(
                        Text.translatable("screen.starrealm.delete"),
                        button -> deleteCurrent()
                )
                .position(centerX + 4, 122)
                .width(98)
                .build();
        this.addDrawableChild(this.deleteButton);

        // v2.7：设为导航目标 / 清除导航（小地图会出现指向箭头）。
        this.navButton = ButtonWidget.builder(
                        Text.literal("➤ 设为导航目标"),
                        button -> toggleNavTarget()
                )
                .position(centerX - 102, 150)
                .width(204)
                .build();
        this.addDrawableChild(this.navButton);

        if (!this.markers.isEmpty()) {
            this.nameField.setText(this.markers.get(this.index).name());
        }
        refreshButtons();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);

        context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 16, 0xffffffff);

        String currentName = this.markers.isEmpty()
                ? Text.translatable("screen.starrealm.empty").getString()
                : this.markers.get(this.index).name();
        context.drawCenteredTextWithShadow(
                this.textRenderer,
                Text.literal(currentName),
                this.width / 2,
                176,
                0xffffffff
        );
        String nav = this.session.markers().navTarget();
        context.drawCenteredTextWithShadow(
                this.textRenderer,
                Text.literal(nav == null ? "§7导航：未设置" : "§b导航目标：➤ " + nav),
                this.width / 2,
                190,
                0xffffffff
        );
    }

    @Override
    public void removed() {
        this.session.saveAsync();
    }

    private void addMarker() {
        String name = this.nameField.getText().trim();
        if (name.isEmpty()) {
            name = Text.translatable("screen.starrealm.default").getString() + " " + (this.markers.size() + 1);
        }
        if (name.length() > 32) {
            name = name.substring(0, 32);
        }

        this.markers.add(new Marker(name, this.anchor.getX(), this.anchor.getY(), this.anchor.getZ()));
        this.index = this.markers.size() - 1;
        this.nameField.setText(name);
        commit();
    }

    private void renameCurrent() {
        if (this.markers.isEmpty()) {
            return;
        }
        String name = this.nameField.getText().trim();
        if (name.isEmpty()) {
            name = this.markers.get(this.index).name();
        }
        if (name.length() > 32) {
            name = name.substring(0, 32);
        }

        Marker old = this.markers.get(this.index);
        this.markers.set(this.index, new Marker(name, old.x(), old.y(), old.z()));
        this.nameField.setText(name);
        commit();
    }

    private void deleteCurrent() {
        if (this.markers.isEmpty()) {
            return;
        }

        Marker removed = this.markers.remove(this.index);
        this.session.markers().clearNavTargetIf(removed.name());
        if (this.markers.isEmpty()) {
            this.index = 0;
            this.nameField.setText("");
        } else {
            this.index = Math.min(this.index, this.markers.size() - 1);
            this.nameField.setText(this.markers.get(this.index).name());
        }
        commit();
    }

    private void moveSelection(int direction) {
        if (this.markers.isEmpty()) {
            return;
        }
        this.index = Math.floorMod(this.index + direction, this.markers.size());
        this.nameField.setText(this.markers.get(this.index).name());
        refreshButtons();
    }

    /** 把当前选中标记设为导航目标；已是目标则清除。 */
    private void toggleNavTarget() {
        if (this.markers.isEmpty()) return;
        String current = this.session.markers().navTarget();
        String selected = this.markers.get(this.index).name();
        this.session.markers().setNavTarget(current != null && current.equals(selected) ? null : selected);
        this.session.saveAsync();
        refreshButtons();
    }

    private void commit() {
        this.session.markers().replaceAll(this.markers);
        this.session.saveAsync();
        refreshButtons();
    }

    private void refreshButtons() {
        boolean hasMarkers = !this.markers.isEmpty();
        this.previousButton.active = hasMarkers && this.markers.size() > 1;
        this.nextButton.active = hasMarkers && this.markers.size() > 1;
        this.renameButton.active = hasMarkers;
        this.deleteButton.active = hasMarkers;
        this.navButton.active = hasMarkers;
        if (hasMarkers) {
            String nav = this.session.markers().navTarget();
            String selected = this.markers.get(this.index).name();
            this.navButton.setMessage(Text.literal(
                    nav != null && nav.equals(selected) ? "✕ 清除导航目标" : "➤ 设为导航目标"));
        } else {
            this.navButton.setMessage(Text.literal("➤ 设为导航目标"));
        }
    }
}
