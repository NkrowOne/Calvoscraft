package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Calvomatica;
import gg.calvos.craft.juego.Texto;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.DoubleFunction;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Brightness;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityProcessor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntitySpawnRequest;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Interaction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Todo lo que se mueve o brilla en la ciudad: vecinos, noria, avioneta, rótulos y animales.
 * Nada de esto se guarda con el mundo: se crea cuando hay alguien cerca y se rehace si falta.
 */
public final class Vida {
	public static final String ETIQUETA = "calvoscraft_vida";
	public static final String VECINO = "calvoscraft_vecino";
	static final int CICLO = 40;
	private static final Brightness LUZ = new Brightness(15, 15);

	private static final class Pieza {
		final double x;
		final double y;
		final double z;
		final Supplier<Entity> crear;
		Entity entidad;

		Pieza(double x, double y, double z, Supplier<Entity> crear) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.crear = crear;
		}

		boolean viva() {
			return this.entidad != null && !this.entidad.isRemoved();
		}
	}

	/** Pieza que da vueltas: su forma depende del ángulo. */
	private record Giro(Pieza pieza, DoubleFunction<Transformation> forma, double porCiclo) {
	}

	private static final class Paseante {
		static final double PASO = 0.085;
		final Pieza pieza;
		final double[][] ruta;
		double en;
		int parado;

		Paseante(Pieza pieza, double[][] ruta, double en) {
			this.pieza = pieza;
			this.ruta = ruta;
			this.en = en;
		}
	}

	private static final List<Pieza> PIEZAS = new ArrayList<>();
	private static final List<Giro> GIROS = new ArrayList<>();
	private static final List<Paseante> PASEANTES = new ArrayList<>();
	private static final Set<Entity> PROPIAS = Collections.newSetFromMap(new IdentityHashMap<>());

	private Vida() {
	}

	public static void registrar() {
		// Las que quedaron guardadas en una sesión anterior sobran: ya hay otra en su sitio.
		ServerEntityEvents.ENTITY_LOAD.register((e, nivel) -> {
			if (e.entityTags().contains(ETIQUETA) && !PROPIAS.contains(e)) {
				nivel.getServer().execute(e::discard);
			}
		});
		ServerEntityEvents.ENTITY_UNLOAD.register((e, nivel) -> PROPIAS.remove(e));
	}

	// --- Creación ---------------------------------------------------------------------------------

	private static double n(JsonObject o, String clave) {
		return o.get(clave).getAsDouble();
	}

	public static void preparar(ServerLevel nivel) {
		Noria.limpiar();
		PIEZAS.clear();
		GIROS.clear();
		PASEANTES.clear();
		JsonObject ivy = Boceto.DATOS.getAsJsonObject("ivy");
		poner(n(ivy, "x"), n(ivy, "y"), n(ivy, "z"), () -> Ivy.crear(nivel, (float) n(ivy, "giro")));
		texto(nivel, n(ivy, "x"), n(ivy, "y") + 2.15, n(ivy, "z"), "&d&lIvy", 1.2F, null);
		velo(nivel, -1, "minecraft:light_blue_stained_glass", "&b&lTU PARCELA");
		velo(nivel, 1, "minecraft:lime_stained_glass", "&a&lMUNDO SALVAJE");
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("neones")) {
			JsonObject o = e.getAsJsonObject();
			texto(nivel, n(o, "x"), n(o, "y"), n(o, "z"), "&l" + o.get("t").getAsString(), (float) n(o, "e"), (float) n(o, "giro"));
		}
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("norias")) {
			noria(nivel, e.getAsJsonObject());
		}
		JsonObject maquina = Boceto.DATOS.getAsJsonObject("calvomatica");
		double mx = n(maquina, "x"), my = n(maquina, "y"), mz = n(maquina, "z");
		poner(mx - 2.2, my - 2, mz, () -> {
			Interaction i = new Interaction(EntityTypes.INTERACTION, nivel);
			i.setWidth(6.2F);
			i.setHeight(5.5F);
			i.setResponse(true);
			i.addTag(Calvomatica.ETIQUETA);
			return i;
		});
		texto(nivel, mx - 4, my + 15, mz, "&6&lLA CALVOMÁTICA", 3F, null);
		avioneta(nivel);
		paseos(nivel);
		animales(nivel);
	}

	/** Algo que aparece un rato y no debe guardarse con el mundo. */
	public static void pasajera(ServerLevel nivel, Entity e) {
		e.addTag(ETIQUETA);
		PROPIAS.add(e);
		nivel.addFreshEntity(e);
	}

	private static Pieza poner(double x, double y, double z, Supplier<Entity> crear) {
		Pieza p = new Pieza(x, y, z, crear);
		PIEZAS.add(p);
		return p;
	}

	static Entity deNbt(ServerLevel nivel, String nbt) {
		try {
			return EntityType.loadEntityRecursive(TagParser.parseCompoundFully(nbt), nivel, new EntitySpawnRequest(EntitySpawnReason.STRUCTURE, true), EntityProcessor.NOP);
		} catch (CommandSyntaxException e) {
			throw new IllegalStateException(nbt, e);
		}
	}

	/** @param giro hacia dónde mira el rótulo, o null para que siga al jugador */
	private static void texto(ServerLevel nivel, double x, double y, double z, String texto, float tamano, Float giro) {
		Component c = Texto.de(texto);
		poner(x, y, z, () -> {
			Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
			t.setText(c);
			t.setLineWidth(1000);
			t.setBackgroundColor(0);
			t.setFlags(Display.TextDisplay.FLAG_SHADOW);
			t.setBrightnessOverride(LUZ);
			t.setTransformation(new Transformation(null, null, new Vector3f(tamano), null));
			t.setViewRange(1.6F);
			if (giro == null) {
				t.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
			} else {
				t.setYRot(giro);
			}
			return t;
		});
	}

	private static Display.BlockDisplay bloque(ServerLevel nivel, String estado, boolean brilla) {
		Display.BlockDisplay b = new Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, nivel);
		b.setBlockState(Boceto.bloque(estado));
		if (brilla) {
			b.setBrightnessOverride(LUZ);
		}
		return b;
	}

	private static void velo(ServerLevel nivel, int lado, String cristal, String rotulo) {
		var c = Ciudad.centroPortal(lado);
		poner(c.x, c.y + 3, c.z, () -> {
			Display.BlockDisplay b = bloque(nivel, cristal, true);
			b.setTransformation(new Transformation(new Vector3f(-3.6F, -3.6F, -0.55F), null, new Vector3f(7.2F, 7.2F, 0.1F), null));
			return b;
		});
		texto(nivel, c.x, c.y + 9.2, c.z + 0.6, rotulo, 5F, null);
	}

	// --- Noria y avioneta ---------------------------------------------------------------------------

	private static void girar(ServerLevel nivel, double x, double y, double z, Supplier<Display> crear, DoubleFunction<Transformation> forma, double porCiclo) {
		Pieza p = poner(x, y, z, () -> {
			Display d = crear.get();
			d.setViewRange(4);
			d.setTransformation(forma.apply(porCiclo * (nivel.getServer().getTickCount() / CICLO)));
			return d;
		});
		GIROS.add(new Giro(p, forma, porCiclo));
	}

	/** Caja de tamaño (a, b, c) centrada en un punto del plano de la noria, girada con ella o siempre derecha. */
	private static Transformation caja(double radio, double fase, double prof, double bajar, double inclinacion, float a, float b, float c) {
		Quaternionf q = new Quaternionf().rotateZ((float) inclinacion);
		Vector3f t = new Vector3f((float) (radio * Math.cos(fase)), (float) (radio * Math.sin(fase) - bajar), (float) prof);
		return new Transformation(t.sub(q.transform(new Vector3f(a / 2, b / 2, c / 2))), q, new Vector3f(a, b, c), null);
	}

	private static void interaccionNoria(ServerLevel nivel, double x, double y, double z, float ancho, float alto) {
		poner(x, y, z, () -> {
			Interaction i = new Interaction(EntityTypes.INTERACTION, nivel);
			i.setWidth(ancho);
			i.setHeight(alto);
			i.setResponse(true);
			i.addTag(Noria.ETIQUETA);
			return i;
		});
	}

	private static void noria(ServerLevel nivel, JsonObject o) {
		double x = n(o, "x"), y = n(o, "y"), z = n(o, "z"), r = n(o, "r");
		double paso = Math.toRadians(10);
		int tramos = 16;
		float largo = (float) (2 * r * Math.tan(Math.PI / tramos)) + 0.2F;
		String[] colores = {"blue", "white"};
		for (int cara = -1; cara <= 1; cara += 2) {
			double prof = cara * 1.5;
			for (int i = 0; i < tramos; i++) {
				double f = i * Math.TAU / tramos;
				girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:white_concrete", true), a -> caja(r, a + f, prof, 0, a + f, 0.5F, largo, 0.4F), paso);
			}
			for (int i = 0; i < 4; i++) {
				double f = i * Math.PI / 4;
				girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:light_gray_concrete", true), a -> caja(0, 0, prof, 0, a + f, (float) (2 * r), 0.3F, 0.3F), paso);
			}
		}
		girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:blue_concrete", true), a -> caja(0, 0, 0, 0, a, 1.6F, 1.6F, 5.4F), paso);
		for (int i = 0; i < 8; i++) {
			double f = i * Math.TAU / 8;
			String c = colores[i % colores.length];
			girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:" + c + "_concrete", false), a -> caja(r, a + f, 0, 2.55, 0, 2F, 0.7F, 2F), paso);
			girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:light_blue_stained_glass", false), a -> caja(r, a + f, 0, 1.40, 0, 1.9F, 1.6F, 1.9F), paso);
			girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:" + c + "_concrete", false), a -> caja(r, a + f, 0, 0.50, 0, 2.2F, 0.25F, 2.2F), paso);
			girar(nivel, x, y, z, () -> bloque(nivel, "minecraft:white_concrete", false), a -> caja(r, a + f, 0, 0, 0, 0.3F, 0.3F, 3.4F), paso);
		}
		double suelo = Boceto.pisar((int) Math.floor(x), (int) Math.round(y - r - 4.5), (int) Math.floor(z));
		Noria.registrarRueda(x, y, z, r, suelo);
		texto(nivel, x, suelo + 2.9, z, "&b&lLA NORIA\n&fClic derecho para subir", 1.35F, null);
		interaccionNoria(nivel, x, suelo, z, 5.2F, 4.2F);
		interaccionNoria(nivel, x, suelo, z - 4.2, 3.2F, 3.2F);
		interaccionNoria(nivel, x, suelo, z + 4.2, 3.2F, 3.2F);
	}

	/** Punto de la avioneta: gira alrededor de la plaza a 78 bloques, con el morro hacia delante. */
	private static Transformation vuelo(double a, double delante, double arriba, double lado, float largo, float alto, float ancho) {
		Quaternionf q = new Quaternionf().rotateY((float) -a);
		Vector3f t = q.transform(new Vector3f((float) (78 + lado - ancho / 2), (float) (arriba - alto / 2), (float) (delante - largo / 2)));
		return new Transformation(t, q, new Vector3f(ancho, alto, largo), null);
	}

	private static void avioneta(ServerLevel nivel) {
		double paso = Math.toRadians(4.5);
		record Trozo(String bloque, double delante, double arriba, double lado, float largo, float alto, float ancho) {
		}
		for (Trozo t : List.of(
			new Trozo("white_concrete", 0, 0, 0, 5F, 1.2F, 1.2F), new Trozo("light_blue_concrete", 3, 0, 0, 1.2F, 0.9F, 0.9F), new Trozo("light_blue_stained_glass", 0.8, 0.9, 0, 1.4F, 0.8F, 1F),
			new Trozo("blue_concrete", 0.6, 0.5, 0, 1.6F, 0.2F, 7.4F), new Trozo("blue_concrete", -2.2, 0.2, 0, 1F, 0.2F, 3F), new Trozo("light_blue_concrete", -2.2, 0.9, 0, 1F, 1.4F, 0.2F),
			new Trozo("gray_concrete", 3.8, 0, 0, 0.3F, 2.4F, 0.3F), new Trozo("white_concrete", -4.6, 0, 0, 4F, 0.08F, 0.08F), new Trozo("white_concrete", -13.3, 0, 0, 13.4F, 2.6F, 0.1F)
		)) {
			girar(nivel, 0.5, 158, 0.5, () -> bloque(nivel, "minecraft:" + t.bloque, true), a -> vuelo(a, t.delante, t.arriba, t.lado, t.largo, t.alto, t.ancho), paso);
		}
		for (int cara = -1; cara <= 1; cara += 2) {
			int s = cara;
			girar(nivel, 0.5, 158, 0.5, () -> {
				Display.TextDisplay t = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, nivel);
				t.setText(Texto.de("&9&lCALVOS.GG"));
				t.setBackgroundColor(0);
				t.setBrightnessOverride(LUZ);
				return t;
			}, a -> {
				Quaternionf q = new Quaternionf().rotateY((float) -a);
				Vector3f p = q.transform(new Vector3f(78 + s * 0.09F, -0.95F, -13.3F));
				return new Transformation(p, q.rotateY((float) (s * Math.PI / 2)), new Vector3f(8.2F), null);
			}, paso);
		}
	}

	// --- Vecinos y animales ----------------------------------------------------------------------------

	private static void paseos(ServerLevel nivel) {
		int numero = 0;
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("paseos")) {
			JsonArray puntos = e.getAsJsonArray();
			double[][] ruta = new double[puntos.size()][];
			for (int i = 0; i < ruta.length; i++) {
				JsonArray p = puntos.get(i).getAsJsonArray();
				ruta[i] = new double[] {p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()};
			}
			for (int k = 0; k < 2; k++) {
				int skin = numero++ % 8;
				int inicio = k * ruta.length / 2 + numero * 7 % 20;
				double[] p = ruta[inicio % ruta.length];
				Pieza pieza = poner(p[0], p[1], p[2], () -> deNbt(nivel, """
					{id:"minecraft:mannequin",immovable:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,hide_description:1b,Tags:["%s"],
					 profile:{texture:"calvoscraft:entity/vecino_%d",model:"wide"}}""".formatted(VECINO, skin)));
				PASEANTES.add(new Paseante(pieza, ruta, inicio % ruta.length));
			}
		}
	}

	private static void animales(ServerLevel nivel) {
		for (JsonElement e : Boceto.DATOS.getAsJsonArray("animales")) {
			JsonObject o = e.getAsJsonObject();
			JsonArray tipos = o.getAsJsonArray("tipos");
			for (int i = 0; i < tipos.size(); i++) {
				double a = i * Math.TAU / tipos.size();
				String tipo = tipos.get(i).getAsString();
				double x = n(o, "x") + 5 * Math.cos(a), z = n(o, "z") + 5 * Math.sin(a);
				double y = Boceto.pisar((int) Math.floor(x), (int) n(o, "y"), (int) Math.floor(z));
				poner(x, y, z, () -> deNbt(nivel, "{id:\"minecraft:" + tipo + "\",Invulnerable:1b,PersistenceRequired:1b}"));
			}
		}
	}

	// --- Cada tick ------------------------------------------------------------------------------------

	private static boolean hayPublico(ServerLevel nivel) {
		for (ServerPlayer j : nivel.players()) {
			if (Plano.radio(j.getBlockX(), j.getBlockZ()) < 330) {
				return true;
			}
		}
		return false;
	}

	public static void tick(ServerLevel nivel) {
		int t = nivel.getServer().getTickCount();
		if (t % 2 != 0 || !hayPublico(nivel)) {
			return;
		}
		if (t % 20 == 0) {
			for (Pieza p : PIEZAS) {
				if (!p.viva() && nivel.isPositionEntityTicking(BlockPos.containing(p.x, p.y, p.z))) {
					p.entidad = p.crear.get();
					p.entidad.setPos(p.x, p.y, p.z);
					pasajera(nivel, p.entidad);
				}
			}
		}
		if (t % CICLO == 0) {
			for (Giro g : GIROS) {
				if (g.pieza.viva()) {
					Display d = (Display) g.pieza.entidad;
					d.setTransformationInterpolationDuration(CICLO);
					d.setTransformationInterpolationDelay(0);
					d.setTransformation(g.forma.apply(g.porCiclo * (t / CICLO + 1)));
				}
			}
		}
		for (Paseante p : PASEANTES) {
			if (p.pieza.viva()) {
				andar(nivel, p);
			}
		}
		if (t % 6 == 0) {
			for (JsonElement e : Boceto.DATOS.getAsJsonArray("particulas")) {
				JsonObject o = e.getAsJsonObject();
				nivel.sendParticles(ParticleTypes.SPLASH, n(o, "x"), n(o, "y"), n(o, "z"), 12, 0.5, 0.2, 0.5, 0.1);
			}
		}
	}

	private static void andar(ServerLevel nivel, Paseante p) {
		Entity v = p.pieza.entidad;
		Player cerca = nivel.getNearestPlayer(v, 2.6);
		if (cerca != null && !cerca.isSpectator()) {
			mirar(v, cerca.getX() - v.getX(), cerca.getZ() - v.getZ());
			return;
		}
		if (p.parado > 0) {
			p.parado--;
			return;
		}
		if (nivel.getRandom().nextInt(400) == 0) {
			p.parado = 20 + nivel.getRandom().nextInt(60);
			return;
		}
		// Los puntos de la ruta están a medio bloque unos de otros.
		p.en = (p.en + Paseante.PASO * 2 * 2) % p.ruta.length;
		double[] a = p.ruta[(int) p.en];
		double[] b = p.ruta[((int) p.en + 1) % p.ruta.length];
		double f = p.en - (int) p.en;
		mirar(v, b[0] - a[0], b[2] - a[2]);
		v.setPos(a[0] + (b[0] - a[0]) * f, f < 0.5 ? a[1] : b[1], a[2] + (b[2] - a[2]) * f);
	}

	private static void mirar(Entity v, double dx, double dz) {
		float giro = (float) Math.toDegrees(Math.atan2(-dx, dz));
		v.setYRot(giro);
		v.setYHeadRot(giro);
		v.setYBodyRot(giro);
	}
}
