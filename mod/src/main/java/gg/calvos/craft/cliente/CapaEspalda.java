package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import gg.calvos.craft.red.EspaldaPayload;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import org.joml.Matrix4f;

/** Lo que cada jugador lleva a la espalda, pegado a su cuerpo: se agacha y se gira con él. Quién lleva qué lo dice el servidor (juego/Espalda.java). */
public final class CapaEspalda extends RenderLayer<AvatarRenderState, PlayerModel> {
	private record Dibujo(ItemStack objeto, float baja, String colgado) {
	}

	/** @param viva nula si es un objeto */
	private record Preparado(ItemStackRenderState estado, CriaturaPuesta viva, float baja, String colgado) {
	}

	/** Lo que está vivo, y qué figura es. */
	private static final Map<String, String> VIVAS = Map.of("arma/buho", "buho", Espalda.DISFRAZ, "dinosaurio");
	/** Lo que abulta la ropa por encima del hombro, en puntos del dibujo. */
	private static final float MANGA = 0.25F;

	/** La luz más alta: con ella no se oscurece. */
	private static final int ENCENDIDO = 0xF000F0;
	/** Lo que baja el dibujo de un jugador al agacharse, en sus bloques: el disfraz sigue con los pies en el suelo. */
	private static final float AGACHADO = 2 / 16F / 0.9375F;
	private static final RenderStateDataKey<List<Preparado>> CLAVE = RenderStateDataKey.create(() -> "calvoscraft:espalda");
	private static Map<UUID, List<Dibujo>> puestas = Map.of();

	private CapaEspalda(RenderLayerParent<AvatarRenderState, PlayerModel> de) {
		super(de);
	}

	static void registrar() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((tipo, dibujante, ayuda, contexto) -> {
			if (dibujante instanceof AvatarRenderer<?> a) {
				ayuda.register(new CapaEspalda(a));
			}
		});
		CriaturaPuesta.registrar();
	}

	static void recibir(List<Puesta> nuevas) {
		Map<UUID, List<Dibujo>> m = new HashMap<>();
		for (Puesta p : nuevas) {
			m.computeIfAbsent(p.quien(), k -> new ArrayList<>(2)).add(dibujo(p));
		}
		puestas = m;
		CriaturaPuesta.olvidar(m.keySet());
	}

	/** Lo que lleva puesto alguien hace algo una vez. Puede llegar antes que el aviso de que lo lleva. */
	static void gesto(UUID quien, String modelo, String gesto) {
		String figura = VIVAS.get(modelo);
		if (figura != null) {
			try {
				CriaturaPuesta.de(quien, figura).pedir(gesto);
			} catch (IllegalArgumentException e) {
				CalvosCraft.LOG.warn("Un gesto que este modpack no conoce: {}", gesto);
			}
		}
	}

	private static Dibujo dibujo(Puesta p) {
		ItemStack i = new ItemStack(Items.PAPER);
		i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(CalvosCraft.ID, p.modelo()));
		i.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(0xFF000000 | p.color())));
		return new Dibujo(i, p.baja(), Espalda.COLGADOS.containsKey(p.modelo()) ? p.modelo() : null);
	}

	/**
	 * El jugador de pie y con esto a la espalda, sea lo que sea lo que lleve o esté haciendo ahora: sin armadura ni nada en las manos, para que se vea su skin (ver Probador).
	 * No sale de su entidad porque los mods de posturas lo dibujarían, por ejemplo, remando.
	 */
	static AvatarRenderState probar(LocalPlayer yo, Puesta p) {
		AvatarRenderState s = solo(yo);
		poner(yo, s, List.of(dibujo(p)));
		return s;
	}

	/** El jugador de pie, sin nada encima. */
	static AvatarRenderState solo(LocalPlayer yo) {
		AvatarRenderState s = new AvatarRenderState();
		s.entityType = yo.getType();
		s.id = yo.getId();
		s.skin = yo.getSkin();
		s.boundingBoxWidth = yo.getBbWidth();
		s.boundingBoxHeight = yo.getBbHeight();
		s.showHat = yo.isModelPartShown(PlayerModelPart.HAT);
		s.showJacket = yo.isModelPartShown(PlayerModelPart.JACKET);
		s.showLeftSleeve = yo.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
		s.showRightSleeve = yo.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
		s.showLeftPants = yo.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
		s.showRightPants = yo.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
		return s;
	}

	/** Antes de dibujar a un jugador (ver AvatarRendererMixin). Con algo a la espalda, la capa no se ve: lo atravesaría. */
	public static void preparar(LivingEntity quien, AvatarRenderState s) {
		List<Dibujo> l = s.isInvisible ? null : puestas.get(quien.getUUID());
		if (l == null) {
			s.setData(CLAVE, null);
		} else {
			poner(quien, s, l);
		}
	}

	private static void poner(LivingEntity quien, AvatarRenderState s, List<Dibujo> l) {
		s.setData(CLAVE, l.stream().map(d -> preparado(quien, s, d)).toList());
		s.showCape = false;
		if (Espalda.DISFRAZ.equals(l.getFirst().colgado)) {
			// Dentro del disfraz no se ve a nadie: solo lo que lleva en la mano.
			s.isInvisible = true;
			s.isInvisibleToPlayer = true;
			s.headEquipment = s.chestEquipment = s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
			s.headItem.clear();
			s.wornHeadType = null;
			s.parrotOnLeftShoulder = s.parrotOnRightShoulder = null;
			s.arrowCount = s.stingerCount = 0;
		}
	}

	private static Preparado preparado(LivingEntity quien, AvatarRenderState s, Dibujo d) {
		String figura = d.colgado == null ? null : VIVAS.get(d.colgado);
		ItemStackRenderState estado = null;
		CriaturaPuesta viva = null;
		if (figura != null) {
			viva = CriaturaPuesta.de(quien.getUUID(), figura);
			viva.avanzar(quien, s);
		} else {
			estado = new ItemStackRenderState();
			Minecraft.getInstance().getItemModelResolver().updateForLiving(estado, d.objeto, d.colgado == null ? ItemDisplayContext.FIXED : ItemDisplayContext.NONE, quien);
		}
		return new Preparado(estado, viva, d.baja, d.colgado);
	}

	@Override
	public void submit(PoseStack p, SubmitNodeCollector c, int luz, AvatarRenderState s, float giro, float cabeceo) {
		List<Preparado> l = s.getData(CLAVE);
		if (l != null) {
			l.forEach(d -> this.dibujar(p, c, luz, s, d));
		}
	}

	private void dibujar(PoseStack p, SubmitNodeCollector c, int luz, AvatarRenderState s, Preparado d) {
		p.pushPose();
		if (Espalda.DISFRAZ.equals(d.colgado)) {
			// Viste a quien lo lleva de los pies a la cabeza: no sigue a su cuerpo, sino a lo que hace.
			p.translate(0, Espalda.COLGADOS.get(Espalda.DISFRAZ).y() / 16 - (s.isCrouching ? AGACHADO : 0), 0);
			p.mulPose(new Matrix4f().rotateX(Mth.PI));
			d.viva.dibujar(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
			p.popPose();
			return;
		}
		this.getParentModel().body.translateAndRotate(p);
		if (d.viva != null) {
			posar(p, d.colgado, s, this.getParentModel().body.xRot);
			d.viva.dibujar(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
			p.popPose();
			return;
		}
		if (d.colgado != null) {
			luz = colgar(p, d.colgado, s, luz, d.baja);
			d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
			p.popPose();
			return;
		}
		p.translate(0, d.baja / 16, (s.chestEquipment.isEmpty() ? 2.2F : 3.1F) / 16);
		p.rotateDegrees(Axis.XP, 180);
		d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
		p.popPose();
	}

	/** Con las garras en el hombro. @param encorva lo que se inclina el cuerpo, que casi no lo inclina a él */
	private static void posar(PoseStack p, String cual, AvatarRenderState s, float encorva) {
		Espalda.Colgado c = Espalda.COLGADOS.get(cual);
		p.translate(c.x() / 16, -MANGA / 16, (c.z() + (s.chestEquipment.isEmpty() ? 0 : 1)) / 16);
		p.mulPose(new Matrix4f().rotateX(Mth.PI - 0.8F * encorva));
	}

	/** Lo coloca y le da su movimiento. @param detras lo que se separa de la espalda @return la luz con la que se ve: el farolillo está siempre encendido */
	private static int colgar(PoseStack p, String cual, AvatarRenderState s, int luz, float detras) {
		Espalda.Colgado c = Espalda.COLGADOS.get(cual);
		float t = s.ageInTicks, y = c.y(), vuelta = c.vuelta(), ladea = c.ladea(), ancho = 1;
		// Con armadura hay que separarlo un poco.
		float z = c.z() + detras + (s.chestEquipment.isEmpty() ? 0 : 1);
		switch (cual) {
			// Colgada de la correa: se balancea con los pasos.
			case "arma/guitarra", "arma/electrica" -> ladea += 3 * Math.min(1, s.walkAnimationSpeed) * Mth.sin(s.walkAnimationPos * 0.6662F);
			// Un aleteo lento; más rápido al correr.
			case "arma/alas" -> ancho = 1 - 0.09F * (1 + Mth.sin(t * 0.12F + s.walkAnimationPos * 0.35F));
			// Con vuelo al andar, y se abre un poco al correr.
			case "arma/manto" -> ancho = 1 + 0.03F * Mth.sin(t * 0.07F) + 0.05F * Math.min(1, s.walkAnimationSpeed) * Mth.sin(s.walkAnimationPos * 0.6F);
			case "arma/mechita" -> {
				y -= 0.25F * Math.abs(Mth.sin(t * 0.08F));
				vuelta += 18 * Mth.sin(t * 0.025F);
				ladea += 4 * Mth.sin(t * 0.05F);
			}
			case "arma/farol" -> {
				y += 0.6F * Mth.sin(t * 0.07F);
				ladea += 4 * Mth.sin(t * 0.05F);
				luz = ENCENDIDO;
			}
			default -> {
			}
		}
		p.translate(c.x() / 16, y / 16, z / 16);
		p.mulPose(new Matrix4f().rotateX(Mth.PI).rotateY(vuelta * Mth.DEG_TO_RAD).rotateZ(ladea * Mth.DEG_TO_RAD));
		p.scale(c.escala() * ancho, c.escala(), c.escala());
		return luz;
	}
}
