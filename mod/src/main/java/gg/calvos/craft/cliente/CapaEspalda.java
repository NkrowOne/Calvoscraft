package gg.calvos.craft.cliente;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.juego.Espalda;
import gg.calvos.craft.red.EspaldaPayload.Puesta;
import gg.calvos.craft.red.EspaldaPayload;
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
	private static final Map<String, String> VIVAS = Map.of("arma/buho", "buho");
	/** Lo que abulta la ropa por encima del hombro, en puntos del dibujo. */
	private static final float MANGA = 0.25F;

	/** La luz más alta: con ella no se oscurece. */
	private static final int ENCENDIDO = 0xF000F0;
	/** Del cuello a los pies, en bloques del dibujo. */
	private static final float PIES = 1.5F;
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
		CriaturaPuesta.registrar();
	}

	static void recibir(List<Puesta> nuevas) {
		Map<UUID, Dibujo> m = new HashMap<>();
		for (Puesta p : nuevas) {
			m.put(p.quien(), dibujo(p));
		}
		puestas = m;
		CriaturaPuesta.olvidar(m.keySet());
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
		poner(yo, s, dibujo(p));
		return s;
	}

	/** Antes de dibujar a un jugador (ver AvatarRendererMixin). Con algo a la espalda, la capa no se ve: lo atravesaría. */
	public static void preparar(LivingEntity quien, AvatarRenderState s) {
		Dibujo d = s.isInvisible ? null : puestas.get(quien.getUUID());
		if (d == null) {
			s.setData(CLAVE, null);
		} else {
			poner(quien, s, d);
		}
	}

	private static void poner(LivingEntity quien, AvatarRenderState s, Dibujo d) {
		String figura = d.colgado == null ? null : VIVAS.get(d.colgado);
		ItemStackRenderState estado = null;
		CriaturaPuesta viva = null;
		if (figura != null) {
			viva = CriaturaPuesta.de(quien, figura);
			viva.avanzar(quien, s);
		} else {
			estado = new ItemStackRenderState();
			Minecraft.getInstance().getItemModelResolver().updateForLiving(estado, d.objeto, d.colgado == null ? ItemDisplayContext.FIXED : ItemDisplayContext.NONE, quien);
		}
		s.setData(CLAVE, new Preparado(estado, viva, d.baja, d.colgado));
		s.showCape = false;
		if (Espalda.DISFRAZ.equals(d.colgado)) {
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

	@Override
	public void submit(PoseStack p, SubmitNodeCollector c, int luz, AvatarRenderState s, float giro, float cabeceo) {
		Preparado d = s.getData(CLAVE);
		if (d == null) {
			return;
		}
		p.pushPose();
		if (Espalda.DISFRAZ.equals(d.colgado)) {
			vestir(p, s);
			d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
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
			luz = colgar(p, d.colgado, s, luz);
			d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
			p.popPose();
			return;
		}
		p.translate(0, d.baja / 16, (s.chestEquipment.isEmpty() ? 2.2F : 3.1F) / 16);
		p.rotateDegrees(Axis.XP, 180);
		d.estado.submit(p, c, luz, LivingEntityRenderer.getOverlayCoords(s, 0), s.outlineColor);
		p.popPose();
	}

	/** Un muñeco hinchable: se bambolea sobre los pies al andar, bota y, al agacharse, se aplasta. */
	private static void vestir(PoseStack p, AvatarRenderState s) {
		Espalda.Colgado c = Espalda.COLGADOS.get(Espalda.DISFRAZ);
		float paso = s.walkAnimationPos * 0.6662F, anda = Math.min(1, s.walkAnimationSpeed), respira = 0.012F * Mth.sin(s.ageInTicks * 0.09F);
		float alto = (s.isCrouching ? 0.84F : 1) + respira + anda * 0.03F * Mth.sin(paso * 2), ancho = (s.isCrouching ? 1.08F : 1) - respira;
		p.translate(0, PIES - anda * 0.05F * Math.abs(Mth.sin(paso)), 0);
		p.mulPose(new Matrix4f().rotateZ(anda * 0.13F * Mth.cos(paso)).rotateY(anda * 0.10F * Mth.sin(paso)).rotateX(anda * 0.05F));
		p.scale(ancho, alto, ancho);
		p.translate(0, c.y() / 16 - PIES, 0);
		p.mulPose(new Matrix4f().rotateX(Mth.PI).rotateY(c.vuelta() * Mth.DEG_TO_RAD));
		p.scale(c.escala(), c.escala(), c.escala());
	}

	/** Con las garras en el hombro. @param encorva lo que se inclina el cuerpo, que casi no lo inclina a él */
	private static void posar(PoseStack p, String cual, AvatarRenderState s, float encorva) {
		Espalda.Colgado c = Espalda.COLGADOS.get(cual);
		p.translate(c.x() / 16, -MANGA / 16, (c.z() + (s.chestEquipment.isEmpty() ? 0 : 1)) / 16);
		p.mulPose(new Matrix4f().rotateX(Mth.PI - 0.8F * encorva));
	}

	/** Lo coloca y le da su movimiento. @return la luz con la que se ve: el farolillo está siempre encendido */
	private static int colgar(PoseStack p, String cual, AvatarRenderState s, int luz) {
		Espalda.Colgado c = Espalda.COLGADOS.get(cual);
		float t = s.ageInTicks, y = c.y(), vuelta = c.vuelta(), ladea = c.ladea(), ancho = 1;
		// Con armadura hay que separarlo un poco.
		float z = c.z() + (s.chestEquipment.isEmpty() ? 0 : 1);
		switch (cual) {
			// Un aleteo lento; más rápido al correr.
			case "arma/alas" -> ancho = 1 - 0.09F * (1 + Mth.sin(t * 0.12F + s.walkAnimationPos * 0.35F));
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
