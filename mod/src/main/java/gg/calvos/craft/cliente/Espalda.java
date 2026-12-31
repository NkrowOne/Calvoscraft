package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;

/** Los complementos que se llevan a la espalda: el servidor dice quién lleva qué ({@link gg.calvos.craft.red.EspaldaPayload}) y aquí se dibujan sobre su cuerpo. */
final class Espalda extends RenderLayer<AvatarRenderState, PlayerModel> {
	/** Por debajo de esta luz no se oscurece el farolillo. */
	private static final int ENCENDIDO = 0xF000F0;
	private static Map<UUID, String> llevan = Map.of();
	private static final Map<String, ItemStack> OBJETOS = new HashMap<>();
	private static final ItemStackRenderState DIBUJO = new ItemStackRenderState();

	private Espalda(RenderLayerParent<AvatarRenderState, PlayerModel> de) {
		super(de);
	}

	@SuppressWarnings("unchecked")
	static void registrar() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((tipo, dibuja, registro, contexto) -> {
			if (dibuja.getModel() instanceof PlayerModel) {
				registro.register(new Espalda((RenderLayerParent<AvatarRenderState, PlayerModel>) (LivingEntityRenderer<?, ?, ?>) dibuja));
			}
		});
	}

	static void recibir(Map<UUID, String> quienes) {
		llevan = quienes;
	}

	private static String que(AvatarRenderState s) {
		Minecraft mc = Minecraft.getInstance();
		Entity e = llevan.isEmpty() || mc.level == null ? null : mc.level.getEntity(s.id);
		return e == null ? null : llevan.get(e.getUUID());
	}

	private static ItemStack objeto(String que) {
		return OBJETOS.computeIfAbsent(que, k -> {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", "arma/" + k));
			return i;
		});
	}

	@Override
	public void submit(PoseStack p, SubmitNodeCollector salida, int luz, AvatarRenderState s, float giro, float inclina) {
		String que = s.isInvisible || s.isSpectator ? null : que(s);
		// Los élitros ocupan el mismo sitio.
		if (que == null || s.chestEquipment.has(DataComponents.GLIDER)) {
			return;
		}
		// Con armadura hay que separarlo un poco.
		float fondo = s.chestEquipment.isEmpty() ? 2 : 3, t = s.ageInTicks;
		p.pushPose();
		this.getParentModel().body.translateAndRotate(p);
		// En píxeles del cuerpo: x hacia su izquierda, y hacia abajo y z hacia atrás.
		switch (que) {
			case "guitarra" -> poner(p, 0, 5.5F, fondo + 1.1F, 0, -38, 0.42F);
			case "alas" -> {
				poner(p, 0, 4, fondo + 0.6F, 0, 0, 0.62F);
				// Un aleteo lento; más rápido al correr.
				p.scale(1 - 0.09F * (1 + Mth.sin(t * 0.12F + s.walkAnimationPos * 0.35F)), 1, 1);
			}
			case "buho" -> poner(p, 5.6F, -4.6F + 0.12F * Mth.sin(t * 0.09F), 0.4F, 180 + 14 * Mth.sin(t * 0.03F), 0, 0.36F);
			case "farol" -> {
				poner(p, -9, -6 + 0.6F * Mth.sin(t * 0.07F), fondo + 2, 180, 4 * Mth.sin(t * 0.05F), 0.4F);
				luz = ENCENDIDO;
			}
			default -> {
				p.popPose();
				return;
			}
		}
		Minecraft mc = Minecraft.getInstance();
		mc.getItemModelResolver().updateForTopItem(DIBUJO, objeto(que), ItemDisplayContext.NONE, mc.level, null, 0);
		DIBUJO.submit(p, salida, luz, OverlayTexture.NO_OVERLAY, s.outlineColor);
		p.popPose();
	}

	/** De pie y mirando hacia atrás; con {@code vuelta} a 180, hacia delante. */
	private static void poner(PoseStack p, float x, float y, float z, float vuelta, float ladea, float escala) {
		p.translate(x / 16, y / 16, z / 16);
		p.mulPose(new Matrix4f().rotateX(Mth.PI).rotateY(vuelta * Mth.DEG_TO_RAD).rotateZ(ladea * Mth.DEG_TO_RAD));
		p.scale(escala, escala, escala);
	}
}
