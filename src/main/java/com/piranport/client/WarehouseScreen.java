package com.piranport.client;

import com.piranport.menu.WarehouseMenu;
import com.piranport.network.WarehousePayload;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = "piranportr", value = Dist.CLIENT)
public final class WarehouseScreen extends AbstractContainerScreen<WarehouseMenu> {
    private final Button[] actions = new Button[13];
    private EditBox search;

    @SubscribeEvent
    public static void backpack(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof InventoryScreen screen)) return;
        event.addListener(Button.builder(text("name"), b -> PacketDistributor.sendToServer(new WarehousePayload(-1, "")))
                .bounds(Math.min(screen.width-78, screen.getGuiLeft()+177), screen.getGuiTop()+4, 76, 18).build());
    }

    public WarehouseScreen(WarehouseMenu menu, Inventory inventory, Component name) {
        super(menu, inventory, name);
        imageWidth=274;
        imageHeight=241;
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("warehouse.piranportr."+key, args);
    }

    private void button(int id, int x, int y, int width, String label) {
        actions[id]=addRenderableWidget(Button.builder(text(label), b ->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
                .bounds(leftPos+x,topPos+y,width,17).build());
    }

    @Override protected void init() {
        super.init();
        button(0,8,23,47,"gear");
        button(1,57,23,47,"ships");
        if (menu.station()) button(2,106,23,63,"fleet");
        button(3,8,140,24,"prev");
        button(4,81,140,24,"next");
        button(5,178,46,88,"sort0");
        button(12,178,108,88,"group00");
        button(6,108,140,61,"store");
        actions[6].setTooltip(Tooltip.create(text("bulk")));
        if (menu.station()) {
            button(7,178,91,88,"service");
            button(9,178,110,88,"ammo");
            button(10,178,129,88,"unload");
            button(11,178,148,88,"swap");
            button(8,178,214,88,"confirm");
            for (int id : new int[]{7,9,10,11}) actions[id].setTooltip(Tooltip.create(text("tip"+id)));
        }
        String old=search==null ? "" : search.getValue();
        search=addRenderableWidget(new EditBox(font,leftPos+179,topPos+24,86,15,text("search")));
        search.setMaxLength(48);
        search.setHint(text("search"));
        search.setValue(old);
        search.setResponder(value -> PacketDistributor.sendToServer(new WarehousePayload(menu.containerId,value)));
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (search.isFocused() && key!=256) return search.keyPressed(key,scan,mods) || search.canConsumeInput();
        return super.keyPressed(key,scan,mods);
    }

    @Override public void render(GuiGraphics g,int mx,int my,float partial) {
        for (int i=0;i<=2;i++) if (actions[i]!=null) actions[i].active=menu.stat(0)!=i;
        actions[3].active=menu.stat(1)>0;
        actions[4].active=menu.stat(1)+1<menu.stat(2);
        actions[5].setMessage(text("sort"+menu.stat(5)));
        actions[5].active=menu.stat(0)!=2;
        actions[12].visible=menu.stat(0)!=2;
        if (actions[12].visible) actions[12].setMessage(text("group"+menu.stat(0)+menu.stat(11)));
        actions[6].active=(menu.stat(4)&1)!=0;
        if (menu.station()) {
            for (int i=7;i<=11;i++) actions[i].visible=menu.stat(0)==2;
            actions[8].active=menu.stat(7)>=0;
        }
        super.render(g,mx,my,partial);
        renderTooltip(g,mx,my);
    }

    @Override protected void renderBg(GuiGraphics g,float partial,int mx,int my) {
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xff20343e);
        g.fill(leftPos+174,topPos+19,leftPos+270,topPos+236,0xff14262e);
        for (var slot : menu.slots) {
            int x=leftPos+slot.x, y=topPos+slot.y;
            g.fill(x-1,y-1,x+17,y+17,0xff101f26);
            g.fill(x,y,x+16,y+16,0xff506573);
        }
    }

    @Override protected void renderLabels(GuiGraphics g,int mx,int my) {
        g.drawString(font,title,8,7,0xffeef6fa,false);
        int tab=menu.stat(0);
        String count=tab==2 ? menu.stat(6)+"/"+menu.stat(3) : menu.stat(3)+"/"+(tab==1 ? 120 : 500);
        g.drawString(font,count,114,7,0xffa4e5db,false);
        g.drawString(font,text("permission"+menu.stat(4)),178,7,0xffefd49a,false);
        g.drawCenteredString(font,(menu.stat(1)+1)+" / "+menu.stat(2),56,145,0xffe4f3f2);
        Component help=text(tab==2 ? "select" : menu.station() && tab==0 ? "choose" : "transfer");
        g.drawWordWrap(font,help,180,68,84,0xffbbd7de);
        if (tab==2 && menu.stat(7)>=0) g.drawWordWrap(font,text("cost",menu.stat(7),menu.stat(8),menu.stat(9),menu.stat(10)),
                180,170,85,0xffffdc94);
    }
}
