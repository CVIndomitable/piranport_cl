package com.piranport.dungeon.client;

import static com.piranport.config.ModEquipmentConfig.FOLLOWERS_ENABLED;

import com.piranport.dungeon.network.ChooseFollowerPayload;
import com.piranport.dungeon.network.FollowerOfferPayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Locale;

public final class FollowerOfferScreen extends Screen {
    private final FollowerOfferPayload offer;
    private boolean answered;

    public FollowerOfferScreen(FollowerOfferPayload offer) {
        super(Component.translatable("dungeon.piranportr.followers.title", offer.slots()));
        this.offer = offer;
    }

    @Override
    public void tick() {
        if (!FOLLOWERS_ENABLED.get()) onClose();
    }

    @Override
    protected void init() {
        int x = (width - 220) / 2;
        int y = (height - 128) / 2;
        for (int i = 0; i < offer.options().size(); i++) {
            var option = offer.options().get(i);
            int selection = i;
            var label = Component.translatable("dungeon.piranportr.followers." + option.hull().toLowerCase(Locale.ROOT))
                    .append("  ").append(Component.translatable("item.piranportr.skin_core_" + option.skin()));
            var button = Button.builder(label, ignored -> answer(selection))
                    .bounds(x, y + i * 21, 160, 20).build();
            button.active = offer.slots() > 0 && minecraft.player != null && option.costs().stream().allMatch(cost ->
                    minecraft.player.getInventory().countItem(cost.getItem()) >= cost.getCount());
            addRenderableWidget(button);
        }
        addRenderableWidget(Button.builder(Component.translatable("dungeon.piranportr.followers.continue"),
                ignored -> answer(-1)).bounds(width / 2 - 65, y + 110, 130, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = (width - 220) / 2 + 164;
        int y = (height - 128) / 2;
        graphics.drawCenteredString(font, title, width / 2, y - 15, 0xFFFFFF);
        for (int i = 0; i < offer.options().size(); i++) {
            int itemX = x;
            int itemY = y + i * 21 + 2;
            for (var cost : offer.options().get(i).costs()) {
                graphics.renderItem(cost, itemX, itemY);
                graphics.renderItemDecorations(font, cost, itemX, itemY);
                if (mouseX >= itemX && mouseX < itemX + 16 && mouseY >= itemY && mouseY < itemY + 16) {
                    graphics.renderTooltip(font, cost, mouseX, mouseY);
                }
                itemX += 28;
            }
        }
    }

    private void answer(int selection) {
        if (answered) return;
        answered = true;
        PacketDistributor.sendToServer(new ChooseFollowerPayload(offer.offerId(), selection));
        super.onClose();
    }

    @Override
    public void onClose() { answer(-2); }

    @Override
    public boolean isPauseScreen() { return false; }
}
