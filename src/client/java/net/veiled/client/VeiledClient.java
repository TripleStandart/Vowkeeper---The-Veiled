package net.veiled.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

import net.veiled.Content;
import net.veiled.Net;

/** The client half: the rite screen and the Pilgrim's look. */
public class VeiledClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(Net.Open.TYPE, (payload, ctx) -> ctx.client().execute(() -> RiteScreen.receive(payload.json())));
		EntityRendererRegistry.register(Content.PILGRIM, PilgrimRenderer::new);
	}
}
