package net.veiled.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.veiled.Content;
import net.veiled.Net;
import net.veiled.VowCandleItem;
import net.minecraft.client.Minecraft;

/** The client half: the rite screen, the Pilgrim's look and the candles' wax colours. */
public class VeiledClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.Open.TYPE, (payload, ctx) -> ctx.client().execute(() -> RiteScreen.receive(payload.json())));
		EntityRendererRegistry.register(Content.PILGRIM, PilgrimRenderer::new);
		EntityRendererRegistry.register(Content.VESPER, VesperRenderer::new);
		CandleTints.register();
		FigureEffects.register();
		VowCandleItem.clientPlayer = () -> {
			var p = Minecraft.getInstance().player;
			return p == null ? null : p.getUUID();
		};
	}
}
