package net.veiled.client;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WanderingTraderRenderer;
import net.minecraft.client.renderer.entity.state.VillagerRenderState;
import net.minecraft.resources.Identifier;

import net.veiled.Compat;

/** The Hooded Pilgrim: the wandering trader's model with a black, rain-soaked robe and a faceless hood. */
public class PilgrimRenderer extends WanderingTraderRenderer {
	static final Identifier TEXTURE = Compat.id("textures/entity/pilgrim.png");

	public PilgrimRenderer(EntityRendererProvider.Context ctx) { super(ctx); }

	@Override
	public Identifier getTextureLocation(VillagerRenderState state) { return TEXTURE; }
}
