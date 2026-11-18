package net.veiled.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

import net.veiled.Compat;

/** Vesper, the Veiled Trader: violet velvet, bone-white lace, a black lace veil and a crown of candles (its flames are particles). */
public class VesperRenderer extends WanderingTraderRenderer {
	static final Identifier TEXTURE = Compat.id("textures/entity/vesper.png");

	public VesperRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

	@Override
	public Identifier getTextureLocation(VillagerRenderState state) { return TEXTURE; }
}
