package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.red.EspaldaPayload;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;

/** Lo que cada jugador lleva a la espalda, pegado a su cuerpo: se agacha y se gira con él. Quién lleva qué lo dice el servidor (juego/Espalda.java). */
public final class CapaEspalda extends RenderLayer<AvatarRenderState, PlayerModel> {
	private record Dibujo(ItemStack objeto, float baja) {
	}

	private record Preparado(ItemStackRenderState estado, float baja) {
	}

	private static final RenderStateDataKey<Preparado> CLAVE = RenderStateDataKey.create(() -> "calvoscraft:espalda");
	private static Map<UUID, Dibujo> puestas = Map.of();

	private CapaEspalda(RenderLayerParent<AvatarRenderState, PlayerModel> de) {
		super(de);
	}

	static void registrar() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((tipo, dibujante, ayuda, contexto) -> {
			if (dibujante instanceof AvatarRenderer<?> a) {
				ayuda.register(new CapaEspalda(a));
			}
		});
	}

	static void recibir(List<Puesta> nuevas) {
		Map<UUID, Dibujo> m = new HashMap<>();
		for (Puesta p : nuevas) {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, p.modelo()));
			i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(0xFF000000 | p.color())));
			m.put(p.quien(), new Dibujo(i, p.baja()));
		}
		puestas = m;
	}

	/** Antes de dibujar a un jugador (ver AvatarRendererMixin). Con algo a la espalda, la capa no se ve: lo atravesaría. */
	public static void preparar(LivingEntity quien, AvatarRenderState s) {
		Dibujo d = s.isInvisible ? null : puestas.get(quien.getUUID());
		if (d == null) {
			s.setData(CLAVE, null);
			return;
		}
		ItemStackRenderState estado = new ItemStackRenderState();
		Minecraft.getInstance().getItemModelResolver().updateForLiving(estado, d.objeto, ItemDisplayContext.FIXED, quien);
		s.setData(CLAVE, new Preparado(estado, d.baja));
		s.showCape = false;
	}

	@Override
	public void submit(PoseStack p, SubmitNodeCollector c, int luz, AvatarRenderState s, float giro, float cabeceo) {
		Preparado d = s.getData(CLAVE);
		if (d == null) {
			return;
		}
		p.pushPose();
		this.getParentModel().body.translateAndRotate(p);
		p.translate(0, d.baja / 16, (s.chestEquipment.isEmpty() ? 2.2F : 3.1F) / 16);
		p.rotateDegrees(Axis.XP, 180);
		d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
		p.popPose();
	}
}
