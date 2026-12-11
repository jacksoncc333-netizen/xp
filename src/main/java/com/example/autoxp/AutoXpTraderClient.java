package com.example.autoxp;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.MerchantScreen;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.play.SelectMerchantTradeC2SPacket;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.VillagerProfession;

/**
 * Client-side mod: right-click a cleric -> buy every Bottle o' Enchanting -> close the screen.
 */
public class AutoXpTraderClient implements ClientModInitializer {

    /** Ticks we keep waiting for the trade screen after right-clicking a cleric. */
    private static int pendingTicks = 0;

    @Override
    public void onInitializeClient() {
        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClient()
                    && hand == Hand.MAIN_HAND
                    && entity instanceof VillagerEntity villager
                    && !villager.isBaby()
                    && villager.getVillagerData().profession().matchesKey(VillagerProfession.CLERIC)) {
                pendingTicks = 40; // 2 seconds to receive the screen + offers
            }
            return ActionResult.PASS;
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
    }

    private void onTick(MinecraftClient client) {
        if (pendingTicks <= 0) return;
        pendingTicks--;

        if (client.player == null || client.interactionManager == null) {
            pendingTicks = 0;
            return;
        }
        if (!(client.currentScreen instanceof MerchantScreen screen)) return;

        MerchantScreenHandler handler = screen.getScreenHandler();
        TradeOfferList offers = handler.getRecipes();
        if (offers.isEmpty()) return; // offers packet hasn't arrived yet

        pendingTicks = 0;
        buyAllXp(client, handler, offers);
    }

    private void buyAllXp(MinecraftClient client, MerchantScreenHandler handler, TradeOfferList offers) {
        ClientPlayerEntity player = client.player;
        ClientPlayNetworkHandler network = client.getNetworkHandler();
        if (player == null || network == null) return;

        boolean hasXpTrade = false;

        for (int i = 0; i
