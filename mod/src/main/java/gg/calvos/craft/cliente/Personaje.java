package gg.calvos.craft.cliente;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.red.MisAmigosPayload.Ficha;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/** El cuerpo de un jugador con su skin, en una ventana: respira, mira hacia el ratón y saluda. No hace falta que esté cerca, ni en línea. */
final class Personaje {
	/** Lo que mide de pies a cabeza en su modelo, y su mitad. */
	private static final float ALTO = 2.125F, MITAD = -1.0625F;
	/** Lo que dura un saludo, en milisegundos. */
	private static final int SALUDO = 1500;
	/** Las de quienes no están en línea, que dice el servidor. */
	private static final Map<String, Supplier<PlayerSkin>> PIELES = new HashMap<>();

	private final Map<PlayerModelType, Model.Simple> modelos = new EnumMap<>(PlayerModelType.class);
	private float lado, arriba;
	private long saluda, antes;

	/** La suya: la que ve todo el mundo si está en línea; si no, la última que llevaba. */
	static PlayerSkin piel(Ficha f) {
		var c = Minecraft.getInstance().getConnection();
		var i = c == null ? null : c.getPlayerInfo(f.id());
		if (i != null) {
			return i.getSkin();
		}
		PlayerSkin suya = f.piel().isEmpty() ? DefaultPlayerSkin.get(f.id()) : PIELES.computeIfAbsent(f.id() + f.piel(), k -> buscada(f)).get();
		return PielesPropias.de(f.id(), suya);
	}

	private static Supplier<PlayerSkin> buscada(Ficha f) {
		String ficha = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + f.piel() + "\"" + (f.fina() ? ",\"metadata\":{\"model\":\"slim\"}" : "") + "}}}";
		Property p = new Property("textures", Base64.getEncoder().encodeToString(ficha.getBytes(StandardCharsets.UTF_8)));
		return Minecraft.getInstance().getSkinManager().createLookup(new GameProfile(f.id(), f.nombre(), new PropertyMap(ImmutableMultimap.of("textures", p))), false);
	}

	void saludar() {
		this.saluda = Util.getMillis();
	}

	/**
	 * Los pies quedan en y + h; lo que no deba verse se recorta antes.
	 * @param h lo que mide de pies a cabeza, en las unidades de ese Pintor, como todo lo demás
	 * @param giro hacia dónde está vuelto, en grados, y ratonX y ratonY, adónde mira
	 */
	void pintar(GuiGraphicsExtractor g, Pintor p, PlayerSkin piel, float x, float y, float w, float h, float giro, float ratonX, float ratonY) {
		long ahora = Util.getMillis();
		float paso = Math.min(1, (ahora - this.antes) / 120F), cx = x + w / 2, cabeza = y + h * .14F, t = ahora / 1000F, u = p.unidad();
		this.antes = ahora;
		this.lado += (Math.clamp((ratonX - cx) / 7, -38, 38) - this.lado) * paso;
		this.arriba += (Math.clamp((ratonY - cabeza) / 9, -18, 22) - this.arriba) * paso;
		Model.Simple m = this.modelos.computeIfAbsent(piel.model(), q -> new Model.Simple(Minecraft.getInstance().getEntityModels().bakeLayer(q == PlayerModelType.SLIM ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), RenderTypes::entityTranslucent));
		m.resetPose();
		ModelPart todo = m.root(), cara = todo.getChild("head"), der = todo.getChild("right_arm"), izq = todo.getChild("left_arm");
		cara.yRot = (float) Math.toRadians(this.lado - giro);
		cara.xRot = (float) Math.toRadians(this.arriba);
		float aire = Mth.sin(t * 1.7F);
		der.zRot = .07F + .025F * aire;
		izq.zRot = -.07F - .025F * aire;
		der.xRot = .04F * Mth.sin(t * 1.1F);
		izq.xRot = -der.xRot;
		float va = (ahora - this.saluda) / (float) SALUDO;
		if (va < 1) {
			float sube = Mth.sin(Math.min(1, Math.min(va / .18F, (1 - va) / .22F)) * (float) Math.PI / 2);
			der.zRot = Mth.lerp(sube, der.zRot, 2.55F + .28F * Mth.sin(va * 26));
			der.xRot = Mth.lerp(sube, der.xRot, -.15F);
		}
		int x0 = Math.round(x * u), y0 = Math.round(y * u), x1 = Math.round((x + w) * u), y1 = Math.round((y + h) * u);
		g.skin(m, piel.body().texturePath(), .97F * (y1 - y0) / ALTO, -4, giro, MITAD, x0, y0, x1, y1);
	}
}
