package gg.calvos.craft.ciudad;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.math.Transformation;
import gg.calvos.craft.juego.Economia;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.MenuIvy;
import gg.calvos.craft.juego.Misiones;
import gg.calvos.craft.juego.Presentacion;
import gg.calvos.craft.juego.Seguimiento;
import gg.calvos.craft.juego.Sesion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/**
 * Ivy, la anfitriona de la plaza. La acompaña Nube, su gato (véase {@link Nube}).
 * Pasea por su zona de juego y se acerca a quien llega. Su aspecto es el de una skin de jugador, en piezas para poder moverla (herramientas/generar_ivy.py). El servidor solo manda posturas y el cliente dibuja el movimiento.
 * Quien no tiene los gráficos del servidor (Bedrock incluido) ve un muñeco normal en el mismo sitio.
 */
public final class Ivy {
	public static final String ETIQUETA = "calvoscraft_ivy";
	private static final JsonObject EJES = Boceto.json("ivy.json");
	private static final int APARECE = 80;
	private static final double ATIENDE = 9;
	/** Con alguien tan cerca deja de pasear. */
	private static final double SE_QUEDA = 5.5;
	private static final double SALUDA = 6.5;
	private static final int ENTRE_SALUDOS = 3 * 60 * 20;
	/** Pasado este tiempo con el menú abierto, ya no dice nada al cerrarlo. */
	private static final int TRAS_MENU = 30 * 20;
	private static final double DEL_REGALO = 64;
	private static final float CUELLO = 22.5F / 16;
	private static final double NOMBRE = 2.12;
	private static final int[] CONFETI = {0x5CFFC8, 0xFACC54, 0xC4A0DE, 0xFF82D6, 0x78DCFF};
	private static final float REPOSO = -6;
	/** Mira por un hueco entre las columnas de la cúpula, hacia la fuente. */
	private static final float GIRO = 67.5F;
	/** Altura del regalo que se ve por encima de la cúpula desde toda la plaza. */
	private static final float CUPULA = 13;
	private static final int ZANCADA = 10;
	private static final double PASO = 0.075 * ZANCADA;

	/** Un sitio de su zona: a su izquierda, hacia delante, y el punto al que mira cuando está allí. */
	private record Lugar(double lado, double frente, double miraLado, double miraFrente) {
	}

	// En todos estos sitios se la ve desde la aparición, sin columnas por medio, y descansa mirando hacia allí.
	private static final Lugar ENTRADA = new Lugar(1.75, 1.0, 12.9, 23.7);
	private static final Lugar RECREATIVA = new Lugar(1.55, -0.2, 3, -0.9);
	private static final Lugar MESA = new Lugar(0.75, -1.75, 0.3, -4);
	private static final List<Lugar> PASEO = List.of(ENTRADA, RECREATIVA, MESA, new Lugar(-2.0, 1.0, 12.9, 23.7), new Lugar(-2.0, 0.2, -3, -1.0));

	/** Lo que Ivy sabe de cada jugador que anda cerca. */
	private static final class Trato {
		boolean cerca;
		int saludado = -ENTRE_SALUDOS;
		boolean pendiente;
		Adorno.Figura regalo;
		Globo aviso;
		Adorno.Figura baliza;
		/** Lo mismo, si juega en Bedrock. */
		FigurasBedrock.Ancla regaloBedrock;
		FigurasBedrock.Ancla avisoBedrock;
		FigurasBedrock.Ancla balizaBedrock;
		/** Lo que le dirá cuando cierre el menú, para no hablarle encima, y hasta cuándo tiene sentido decírselo. */
		String frase;
		int caduca;
	}

	private record Paso(int cuando, Runnable que) {
	}

	static Charla.Repertorio voz;
	private static final Map<UUID, Trato> TRATOS = new HashMap<>();
	private static final List<Paso> PASOS = new ArrayList<>();
	private static final List<Entity> PIEZAS = new ArrayList<>();
	private static ServerLevel nivel;
	private static double x;
	private static double y;
	private static double z;
	/** Dónde está ahora mismo; x, y, z es el centro de su zona. */
	private static double px;
	private static double pz;
	private static Lugar destino;
	private static Lugar aqui;
	private static int salir;
	private static boolean zancada;
	private static UUID espera;
	/** Va a un sitio donde se la vea, aunque haya gente cerca. */
	private static boolean seAparta;

	private static Adorno.Figura cabeza;
	private static Adorno.Figura torso;
	private static Adorno.Figura piernaDerecha;
	private static Adorno.Figura piernaIzquierda;
	private static Adorno.Figura derecho;
	private static Adorno.Figura izquierdo;
	private static Adorno.Muneco sencilla;
	private static FigurasBedrock.Persona deBedrock;
	/** El gesto que hace en Bedrock, donde los anima su propio juego, y hasta cuándo. */
	private static int gestoBedrock;
	private static int gestoBedrockHasta;
	private static Adorno.Zona zona;
	private static Globo rotulo;

	// Postura: pose() la convierte en movimientos.
	private static boolean aire;
	private static float salto;
	private static float brazoDerecho;
	private static float brazoIzquierdo;
	private static float ladeo;
	/** Cuánto abre las piernas al andar, y cuánto adelanta el brazo derecho. */
	private static float compas;
	private static float adelante;
	private static float cuerpo;
	private static float haciaGiro;
	private static float haciaAltura;
	private static int ocupadaHasta;
	private static String cara;
	private static int caraHasta;
	private static int proximoGesto;
	private static float gestoGiro;
	private static float gestoAltura;
	private static int gestoHasta;

	private Ivy() {
	}

	static void preparar(ServerLevel n, JsonObject sitio) {
		nivel = n;
		x = sitio.get("x").getAsDouble();
		y = sitio.get("y").getAsDouble();
		z = sitio.get("z").getAsDouble();
		TRATOS.clear();
		PIEZAS.clear();
		PASOS.clear();
	}

	// --- Montaje -----------------------------------------------------------------------------------

	private static float eje(String pieza, int i) {
		JsonArray a = EJES.getAsJsonArray(pieza);
		// El dibujo mira a z negativa; en el juego, una pieza sin girar mira a z positiva.
		return a.get(i).getAsFloat() / 16 * (i == 1 ? 1 : -1);
	}

	private static <T extends Entity> T poner(T e, double px, double py, double pz, float yaw) {
		e.setPos(px, py, pz);
		e.setYRot(yaw);
		Vida.pasajera(nivel, e);
		PIEZAS.add(e);
		return e;
	}

	private static Adorno.Figura parte(String modelo, double alto) {
		return poner(new Adorno.Figura(nivel, "ivy/" + modelo, Adorno::conGraficos), px, y + alto, pz, GIRO);
	}

	private static void montar() {
		cuerpo = haciaGiro = GIRO;
		haciaAltura = 0;
		salto = ladeo = compas = adelante = 0;
		aqui = ENTRADA;
		destino = null;
		espera = null;
		seAparta = false;
		px = mundoX(aqui.lado, aqui.frente);
		pz = mundoZ(aqui.lado, aqui.frente);
		salir = nivel.getServer().getTickCount() + 120;
		brazoDerecho = REPOSO;
		brazoIzquierdo = -REPOSO;
		ocupadaHasta = caraHasta = gestoHasta = 0;
		proximoGesto = nivel.getServer().getTickCount() + 100;
		cara = "";
		cabeza = parte("cabeza", CUELLO);
		torso = parte("torso", 0);
		piernaDerecha = parte("pierna_derecha", 0);
		piernaIzquierda = parte("pierna_izquierda", 0);
		derecho = parte("brazo_derecho", 0);
		izquierdo = parte("brazo_izquierdo", 0);
		torso.setShadowRadius(0.45F);
		pose(0);
		// Su zona: alfombra, puesto de juego al fondo, recreativa a su izquierda y puf con nevera a su derecha.
		mueble("suelo", 0, -0.7, 0, 1.95F, 0.04F);
		mueble("escritorio", 0, -3.15, 0, 1, eje("escritorio", 1));
		mueble("silla", -1.05, -1.9, 28, 1, eje("silla", 1));
		mueble("recreativa", 2.95, -0.95, 58, 1.05F, eje("recreativa", 1) * 1.05F);
		mueble("descanso", -2.95, -0.95, -52, 0.95F, eje("descanso", 1) * 0.95F);
		zona = poner(new Adorno.Zona(nivel, 1.1F, 2.2F, ETIQUETA, j -> !Adorno.esBedrock(j)), px, y, pz, 0);
		rotulo = Globo.nombre(nivel, voz.nombre, CONFETI[0], 0, false).poner(nivel, px, y + NOMBRE, pz);
		rotulo.suavizar(ZANCADA);
		sencilla = poner(
			new Adorno.Muneco(nivel, voz.nombre, ETIQUETA, "{texture:\"minecraft:entity/player/slim/ari\",model:\"slim\"}", Adorno::sencillo).vestir(0x8B66A0, 0x3A345C), px, y, pz, GIRO
		);
		sencilla.mirar(GIRO);
		gestoBedrock = 0;
		deBedrock = new FigurasBedrock.Persona(nivel, voz.id, ETIQUETA).con("cara", 0).con("gesto", 0);
		deBedrock.mirar(GIRO, GIRO, 0);
		poner(deBedrock, px, y, pz, GIRO);
		poner(new FigurasBedrock.Ancla(nivel, "zona_ivy").con("giro", GIRO), x, y, z, 0);
		Nube.aparecer(nivel, px - 1.05 * Math.cos(Math.toRadians(GIRO)), y, pz - 1.05 * Math.sin(Math.toRadians(GIRO)), GIRO);
	}

	private static double mundoX(double lado, double frente) {
		return x + lado * Math.cos(Math.toRadians(GIRO)) - frente * Math.sin(Math.toRadians(GIRO));
	}

	private static double mundoZ(double lado, double frente) {
		return z + lado * Math.sin(Math.toRadians(GIRO)) + frente * Math.cos(Math.toRadians(GIRO));
	}

	private static void mueble(String modelo, double lado, double frente, float yaw, float escala, float alto) {
		Adorno.Figura f = poner(new Adorno.Figura(nivel, "ivy/" + modelo, Adorno::conGraficos), mundoX(lado, frente), y, mundoZ(lado, frente), GIRO + yaw);
		f.setTransformation(Adorno.forma(0, alto, 0, null, escala));
	}

	private static void desmontar() {
		PIEZAS.forEach(Entity::discard);
		PIEZAS.clear();
		if (rotulo != null) {
			rotulo.quitar();
			rotulo = null;
		}
		Nube.quitar();
		PASOS.clear();
		TRATOS.values().forEach(Ivy::quitarRegalo);
		TRATOS.clear();
	}

	// --- Postura -----------------------------------------------------------------------------------

	private static Quaternionf grados(float gx, float gy, float gz) {
		return new Quaternionf().rotationZYX(gz * Mth.DEG_TO_RAD, gy * Mth.DEG_TO_RAD, gx * Mth.DEG_TO_RAD);
	}

	private static void pose(int tics) {
		float sube = salto + (aire ? 0.022F : 0);
		torso.mover(Adorno.forma(0, eje("torso", 1) + salto, 0, null, 1, aire ? 1.02F : 1, aire ? 1.03F : 1), tics);
		piernaDerecha.mover(Adorno.forma(eje("pierna_derecha", 0), eje("pierna_derecha", 1) + salto, 0, grados(compas, 0, 0), 1), tics);
		piernaIzquierda.mover(Adorno.forma(eje("pierna_izquierda", 0), eje("pierna_izquierda", 1) + salto, 0, grados(-compas, 0, 0), 1), tics);
		derecho.mover(Adorno.forma(eje("brazo_derecho", 0), eje("brazo_derecho", 1) + sube, 0, grados(-compas * 0.9F - adelante, 0, brazoDerecho), 1), tics);
		izquierdo.mover(Adorno.forma(eje("brazo_izquierdo", 0), eje("brazo_izquierdo", 1) + sube, 0, grados(compas * 0.9F - adelante * 0.8F, 0, brazoIzquierdo), 1), tics);
		cabeza.mover(Adorno.forma(0, sube, 0, grados(0, 0, ladeo), 1), tics);
	}

	private static void cara(String nueva, int hasta) {
		caraHasta = hasta;
		if (!nueva.equals(cara)) {
			cara = nueva;
			cabeza.modelo("ivy/cabeza" + (nueva.isEmpty() ? "" : "_" + nueva));
			deBedrock.con("cara", FigurasBedrock.cara(nueva));
		}
	}

	/** @param cual 1 saluda, 2 celebra, 3 juega y 4 sigue el ritmo */
	private static void gestoBedrock(int cual, int tics) {
		gestoBedrock = cual;
		gestoBedrockHasta = nivel.getServer().getTickCount() + tics;
		deBedrock.con("gesto", cual);
	}

	private static void luego(int tics, Runnable que) {
		PASOS.add(new Paso(nivel.getServer().getTickCount() + tics, que));
	}

	private static void brazos(int cuando, float d, float i, float alto, int tics) {
		luego(cuando, () -> {
			brazoDerecho = d;
			brazoIzquierdo = i;
			salto = alto;
			pose(tics);
		});
	}

	private static void saludar(int t) {
		if (ocupadaHasta > t) {
			return;
		}
		ocupadaHasta = t + 46;
		cara("contenta", t + 90);
		gestoBedrock(1, 38);
		ladeo = 5;
		brazos(0, -125, -REPOSO, 0, 6);
		for (int i = 0; i < 4; i++) {
			brazos(8 + i * 6, i % 2 == 0 ? -104 : -138, -REPOSO, 0, 5);
		}
		luego(32, () -> ladeo = 0);
		brazos(34, REPOSO, -REPOSO, 0, 8);
	}

	private static void celebrar(int t) {
		PASOS.clear();
		ocupadaHasta = t + 62;
		cara("feliz", t + 100);
		gestoBedrock(2, 60);
		ladeo = 0;
		for (int i = 0; i < 4; i++) {
			brazos(i * 14, -162, 162, 0.3F, 6);
			brazos(i * 14 + 6, -140, 140, 0, 6);
		}
		brazos(56, REPOSO, -REPOSO, 0, 8);
		Nube.festejar(t, 80);
	}

	// --- Cada dos tics -------------------------------------------------------------------------------

	static void tick(ServerLevel n, int t) {
		if (nivel != n) {
			return;
		}
		if (t % 20 == 0) {
			boolean hay = n.isPositionEntityTicking(BlockPos.containing(x, y, z)) && n.players().stream().anyMatch(j -> j.distanceToSqr(x, y, z) < APARECE * APARECE);
			if (!hay || Nube.perdida() || PIEZAS.stream().anyMatch(Entity::isRemoved)) {
				desmontar();
			}
			if (hay && PIEZAS.isEmpty()) {
				montar();
			}
		}
		if (PIEZAS.isEmpty()) {
			return;
		}
		if (t % 20 == 0) {
			sencilla.nombrar();
		}
		deBedrock.andar();
		if (gestoBedrock != 0 && (gestoBedrockHasta <= t || gestoBedrock == 3 && adelante == 0)) {
			gestoBedrock(0, 0);
		}
		for (int i = 0; i < PASOS.size(); i++) {
			if (PASOS.get(i).cuando <= t) {
				PASOS.remove(i--).que.run();
			}
		}
		if (t % ZANCADA == 0) {
			pasear(t);
		}
		// Nube va a su derecha, medio paso por detrás.
		double a = Math.toRadians(cuerpo);
		Nube.seguir(px - 1.1 * Math.cos(a) + 0.15 * Math.sin(a), pz - 1.1 * Math.sin(a) - 0.15 * Math.cos(a), px, pz, cuerpo);
		if (t % 34 == 0) {
			aire = !aire;
			if (ocupadaHasta <= t && destino == null) {
				pose(34);
			}
		}
		if (t % 4 == 0) {
			atender(t);
		}
		if (t % 10 == 0) {
			tratar(t);
		}
	}

	// --- Paseo ---------------------------------------------------------------------------------------

	private static void ir(Lugar l) {
		destino = l;
		gestoHasta = 0;
		adelante = 0;
	}

	private static void pararse() {
		destino = null;
		seAparta = false;
		compas = adelante = 0;
		pose(6);
	}

	private static ServerPlayer compania(double hasta) {
		ServerPlayer cerca = null;
		for (ServerPlayer j : nivel.players()) {
			double d = j.distanceToSqr(px, y, pz);
			if (d < hasta * hasta && !j.isSpectator()) {
				cerca = j;
				hasta = Math.sqrt(d);
			}
		}
		return cerca;
	}

	/** Si no hay una columna entre el jugador y ese punto. */
	private static boolean seVe(ServerPlayer j, double tx, double tz) {
		return nivel.clip(new ClipContext(j.getEyePosition(), new Vec3(tx, y + 1.2, tz), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j)).getType() == HitResult.Type.MISS;
	}

	/** El sitio más cercano a Ivy en el que ese jugador la vería. */
	private static Lugar aLaVistaDe(ServerPlayer j) {
		return PASEO.stream().filter(l -> seVe(j, mundoX(l.lado, l.frente), mundoZ(l.lado, l.frente)))
			.min(Comparator.comparingDouble(l -> Math.hypot(mundoX(l.lado, l.frente) - px, mundoZ(l.lado, l.frente) - pz))).orElse(ENTRADA);
	}

	/** Una zancada cada medio segundo: el cliente dibuja el camino entre una y otra. */
	private static void pasear(int t) {
		ServerPlayer compania = compania(SE_QUEDA);
		if (ocupadaHasta > t) {
			return;
		}
		if (destino == null) {
			ServerPlayer mira = compania(ATIENDE);
			if (mira != null && !seVe(mira, px, pz)) {
				ir(aLaVistaDe(mira));
				seAparta = destino != aqui;
			} else if (compania != null) {
				salir = t + 60;
			} else if (t >= salir) {
				Lugar otro = PASEO.get(nivel.getRandom().nextInt(PASEO.size()));
				if (mira == null || seVe(mira, mundoX(otro.lado, otro.frente), mundoZ(otro.lado, otro.frente))) {
					ir(otro);
				}
			}
			if (destino == null || destino == aqui) {
				destino = null;
				return;
			}
		} else if (compania != null && espera == null && !seAparta && seVe(compania, px, pz)) {
			aqui = null;
			pararse();
			salir = t + 60;
			return;
		}
		double dx = mundoX(destino.lado, destino.frente) - px;
		double dz = mundoZ(destino.lado, destino.frente) - pz;
		double falta = Math.sqrt(dx * dx + dz * dz);
		if (falta < 0.05) {
			llegar(t);
			return;
		}
		double avance = Math.min(1, PASO * (espera == null ? 1 : 1.5) / falta);
		px += dx * avance;
		pz += dz * avance;
		cuerpo = haciaGiro = (float) Math.toDegrees(Math.atan2(-dx, dz));
		haciaAltura = 0;
		zancada = !zancada;
		compas = zancada ? 26 : -26;
		pose(ZANCADA);
		for (Adorno.Figura f : List.of(torso, piernaDerecha, piernaIzquierda, derecho, izquierdo, cabeza)) {
			f.setPosRotInterpolationDuration(ZANCADA);
			f.setPos(px, f.getY(), pz);
			girar(f, cuerpo, 0);
		}
		zona.setPos(px, y, pz);
		rotulo.mover(px, rotulo.y(), pz);
		sencilla.setPos(px, y, pz);
		sencilla.mirar(cuerpo);
		deBedrock.ir(px, pz, ZANCADA);
		deBedrock.mirar(cuerpo, cuerpo, 0);
		for (Trato trato : TRATOS.values()) {
			if (trato.regaloBedrock != null) {
				trato.regaloBedrock.mover(px, y + 3.05, pz);
				trato.avisoBedrock.mover(px, y + 3.55, pz);
			}
			if (trato.regalo != null) {
				trato.regalo.setPos(px, y, pz);
				trato.aviso.mover(px, trato.aviso.y(), pz);
			}
		}
	}

	private static void llegar(int t) {
		aqui = destino;
		pararse();
		salir = t + 100 + nivel.getRandom().nextInt(160);
		cuerpo = (float) Math.toDegrees(Math.atan2(px - mundoX(aqui.miraLado, aqui.miraFrente), mundoZ(aqui.miraLado, aqui.miraFrente) - pz));
		if (espera != null) {
			ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(espera);
			espera = null;
			if (j != null && j.level() == nivel && j.distanceToSqr(x, y, z) < 12 * 12) {
				recibir(j, t, Economia.pendiente(j.getUUID()));
			}
		} else if ((aqui == RECREATIVA || aqui == MESA) && compania(SE_QUEDA) == null) {
			// Una partidita: la mano a los mandos y a celebrar los puntos.
			adelante = 62;
			pose(8);
			gestoBedrock(3, 600);
			salir += 120;
			for (int i = 0; i < 6; i++) {
				float mano = i % 2 == 0 ? 54 : 66;
				luego(12 + i * 14, () -> {
					if (destino == null && adelante > 0) {
						adelante = mano;
						pose(6);
					}
				});
			}
			cara(nivel.getRandom().nextBoolean() ? "contenta" : "sorpresa", t + 120);
		}
	}

	/** A quién mira y con qué cara. */
	private static void atender(int t) {
		ServerPlayer cerca = null;
		double menor = ATIENDE * ATIENDE;
		for (ServerPlayer j : nivel.players()) {
			double d = j.distanceToSqr(px, y, pz);
			if (d < menor && !j.isSpectator() && !j.isInvisible()) {
				menor = d;
				cerca = j;
			}
			if (d < 0.7 && Adorno.conGraficos(j) && !j.isSpectator()) {
				// Es de aire: sin esto se podría estar dentro de ella.
				Vec3 fuera = new Vec3(j.getX() - px, 0, j.getZ() - pz).normalize().scale(0.22);
				j.connection.send(new ClientboundSetEntityMotionPacket(j.getId(), fuera));
			}
		}
		if (destino != null) {
			return;
		}
		float quiere;
		float altura;
		if (cerca != null) {
			quiere = (float) Math.toDegrees(Math.atan2(px - cerca.getX(), cerca.getZ() - pz));
			altura = (float) Math.toDegrees(Math.atan2(y + 1.6 - cerca.getEyeY(), Math.sqrt(menor)));
			gestoHasta = 0;
			if (adelante > 0) {
				adelante = 0;
				pose(6);
			}
			float falta = Mth.wrapDegrees(quiere - cuerpo);
			if (Math.abs(falta) > 38) {
				cuerpo = Mth.wrapDegrees(cuerpo + falta - Math.signum(falta) * 12);
			}
		} else {
			gestos(t);
			quiere = cuerpo + (gestoHasta > t ? gestoGiro : 0);
			altura = gestoHasta > t ? gestoAltura : 0;
		}
		quiere = Mth.wrapDegrees(cuerpo + Mth.clamp(Mth.wrapDegrees(quiere - cuerpo), -50, 50));
		altura = Mth.clamp(altura, -30, 26);
		if (caraHasta <= t) {
			cara(cerca == null && nivel.isDarkOutside() ? "sueno" : "", 0);
		}
		for (Entity e : List.of(torso, piernaDerecha, piernaIzquierda, derecho, izquierdo)) {
			girar(e, cuerpo, 0);
		}
		if (Math.abs(Mth.wrapDegrees(quiere - haciaGiro)) > 2.5 || Math.abs(altura - haciaAltura) > 2.5) {
			haciaGiro = quiere;
			haciaAltura = altura;
			girar(cabeza, quiere, altura);
			sencilla.mirar(quiere);
		}
		deBedrock.mirar(cuerpo, haciaGiro, haciaAltura);
	}

	private static void girar(Entity e, float yaw, float altura) {
		e.setYRot(yaw);
		e.setXRot(altura);
	}

	/** Lo que hace cuando no hay nadie: mira la plaza o a Nube, o sigue el ritmo de los cascos. */
	private static void gestos(int t) {
		if (t < proximoGesto || ocupadaHasta > t || adelante > 0) {
			return;
		}
		RandomSource azar = nivel.getRandom();
		proximoGesto = t + 140 + azar.nextInt(160);
		gestoHasta = t + 70 + azar.nextInt(50);
		switch (azar.nextInt(5)) {
			case 0, 1 -> {
				gestoGiro = -14;
				gestoAltura = 24;
			}
			case 2 -> {
				gestoGiro = azar.nextBoolean() ? 38 : -38;
				gestoAltura = -4;
			}
			case 3 -> {
				gestoGiro = 48;
				gestoAltura = 22;
				cara("contenta", t + 60);
			}
			default -> {
				gestoGiro = 0;
				gestoAltura = 6;
				ocupadaHasta = t + 100;
				gestoBedrock(4, 100);
				cara("feliz", t + 96);
				for (int i = 0; i < 8; i++) {
					float lado = i % 2 == 0 ? 7 : -7;
					luego(i * 12, () -> {
						ladeo = lado;
						pose(10);
						nivel.sendParticles(ParticleTypes.NOTE, px, y + 2.1, pz, 1, 0.4, 0.1, 0.4, 1);
					});
				}
				luego(98, () -> {
					ladeo = 0;
					pose(10);
				});
			}
		}
	}

	/** Quién llega, quién tiene regalo y quién lo acaba de recoger. */
	private static void tratar(int t) {
		TRATOS.entrySet().removeIf(e -> {
			ServerPlayer j = nivel.getServer().getPlayerList().getPlayer(e.getKey());
			if (j != null && j.level() == nivel) {
				return false;
			}
			quitarRegalo(e.getValue());
			// Quien se ha ido del servidor vuelve a tener saludo; quien solo ha salido un momento, no.
			return j == null;
		});
		for (ServerPlayer j : nivel.players()) {
			double d = Math.sqrt(j.distanceToSqr(x, y, z));
			if (d > DEL_REGALO * 1.3 && !TRATOS.containsKey(j.getUUID()) || !Sesion.iniciada(j)) {
				continue;
			}
			Trato trato = TRATOS.computeIfAbsent(j.getUUID(), k -> new Trato());
			boolean pendiente = Economia.pendiente(j.getUUID());
			if (trato.pendiente && !pendiente && d < 16) {
				felicitar(j, t);
			}
			trato.pendiente = pendiente;
			if (trato.frase != null && !conMenu(j)) {
				if (d < 7 && t < trato.caduca) {
					// Si no ha recogido el regalo, se lo recuerda.
					decir(j, pendiente && Charla.conoce(j, voz) ? Charla.rellenar(Charla.una(voz.regalo, j.getRandom()), j) : trato.frase);
				}
				trato.frase = null;
			}
			if (pendiente && d < DEL_REGALO && Adorno.conGraficos(j)) {
				if (trato.regalo == null || trato.regalo.isRemoved()) {
					ponerRegalo(trato, j);
				}
				if (t % 20 == 0) {
					trato.regalo.mover(formaRegalo(t / 20), 20);
				}
			} else if (pendiente && d < DEL_REGALO && Adorno.esBedrock(j)) {
				if (trato.regaloBedrock == null || trato.regaloBedrock.isRemoved()) {
					ponerRegaloBedrock(trato, j);
				}
			} else if (!pendiente || d > DEL_REGALO * 1.2) {
				quitarRegalo(trato);
			}
			if (d > 14) {
				trato.cerca = false;
			} else if (d < SALUDA && !trato.cerca && !j.isSpectator()) {
				trato.cerca = true;
				if (t - trato.saludado > ENTRE_SALUDOS) {
					trato.saludado = t;
					if (destino == null && aqui != MESA && aqui != RECREATIVA && seVe(j, px, pz)) {
						recibir(j, t, pendiente);
					} else {
						// Está liada o la tapa una columna: va adonde se la vea y saluda al llegar.
						espera = j.getUUID();
						ir(aLaVistaDe(j));
					}
				}
			}
		}
	}

	private static Transformation formaRegalo(int paso) {
		return Adorno.forma(0, 3.15F + (paso % 2 == 0 ? 0.07F : -0.05F), 0, new Quaternionf().rotationY(paso % 4 * Mth.HALF_PI), paso % 2 == 0 ? 0.72F : 0.66F);
	}

	private static void ponerRegalo(Trato trato, ServerPlayer j) {
		quitarRegalo(trato);
		trato.regalo = new Adorno.Figura(nivel, "ivy/regalo", otro -> otro == j);
		trato.regalo.setPosRotInterpolationDuration(ZANCADA);
		trato.regalo.setPos(px, y, pz);
		trato.regalo.mover(formaRegalo(0), 0);
		trato.aviso = Globo.aviso(nivel, "&eTu regalo", 0.7F, otro -> otro == j);
		trato.aviso.suavizar(ZANCADA);
		trato.aviso.poner(nivel, px, y + 3.55, pz);
		trato.baliza = new Adorno.Figura(nivel, "ivy/regalo", otro -> otro == j);
		trato.baliza.setPos(x, y + CUPULA, z);
		trato.baliza.setTransformation(Adorno.forma(0, 0, 0, null, 2.4F));
		trato.baliza.setBillboardConstraints(Display.BillboardConstraints.VERTICAL);
		trato.baliza.setViewRange(2);
		Vida.pasajera(nivel, trato.baliza);
		Vida.pasajera(nivel, trato.regalo);
	}

	private static void ponerRegaloBedrock(Trato trato, ServerPlayer j) {
		quitarRegalo(trato);
		trato.regaloBedrock = new FigurasBedrock.Ancla(nivel, "pieza", otro -> otro == j).con("cual", FigurasBedrock.pieza("regalo")).poner(px, y + 3.05, pz);
		trato.avisoBedrock = new FigurasBedrock.Ancla(nivel, "rotulo", otro -> otro == j).con("cual", FigurasBedrock.rotulo("regalo|")).poner(px, y + 3.55, pz);
		trato.balizaBedrock = new FigurasBedrock.Ancla(nivel, "pieza", otro -> otro == j).con("cual", FigurasBedrock.pieza("baliza")).poner(x, y + CUPULA, z);
	}

	private static void quitarRegalo(Trato trato) {
		if (trato.regaloBedrock != null) {
			trato.regaloBedrock.discard();
			trato.avisoBedrock.discard();
			trato.balizaBedrock.discard();
			trato.regaloBedrock = trato.avisoBedrock = trato.balizaBedrock = null;
		}
		if (trato.regalo != null) {
			trato.regalo.discard();
			trato.aviso.quitar();
			trato.baliza.discard();
			trato.regalo = null;
			trato.aviso = null;
		}
	}

	private static boolean conMenu(ServerPlayer j) {
		return Formularios.ocupado(j);
	}

	/** Con un menú abierto se lo guarda y lo dice al cerrarlo. */
	private static void decir(ServerPlayer j, String frase) {
		Trato trato = TRATOS.computeIfAbsent(j.getUUID(), k -> new Trato());
		if (conMenu(j)) {
			trato.frase = frase;
			trato.caduca = nivel.getServer().getTickCount() + TRAS_MENU;
		} else {
			trato.frase = null;
			Bocadillo.decir(nivel, voz, px, y, pz, frase, j);
		}
	}

	/** A quien llega lo saluda con la mano; hablar, solo habla con quien le hace clic. */
	private static void recibir(ServerPlayer j, int t, boolean pendiente) {
		saludar(t);
		Bocadillo.sonido(j, cabeza, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 1.3F);
		if (pendiente) {
			Nube.festejar(t, 40);
		}
	}

	private static void felicitar(ServerPlayer j, int t) {
		int racha = Charla.racha(j);
		List<String> frases = racha > 0 && racha % 30 == 0 ? voz.celebraMes : racha > 0 && racha % 7 == 0 ? voz.celebraSemana : racha >= 3 ? voz.celebraRacha : voz.celebra;
		decir(j, Charla.rellenar(Charla.una(frases, j.getRandom()), j));
		celebrar(t);
		// Cuanto más larga la racha, más confeti.
		int tandas = racha % 7 == 0 ? 5 : racha >= 3 ? 3 : 2;
		for (int i = 0; i < tandas; i++) {
			luego(i * 10, () -> {
				for (int c : CONFETI) {
					nivel.sendParticles(new DustParticleOptions(c, 1), px, y + 2.6, pz, 7, 0.9, 0.5, 0.9, 0);
				}
			});
		}
	}

	static Vec3 donde() {
		return PIEZAS.isEmpty() ? new Vec3(x, y, z) : new Vec3(px, y, pz);
	}

	/** Clic sobre ella. */
	public static void hablar(ServerPlayer jugador) {
		if (Bocadillo.pulsado(jugador)) {
			return;
		}
		int t = jugador.level().getServer().getTickCount();
		if (nivel != null && !PIEZAS.isEmpty()) {
			if (destino != null) {
				aqui = null;
				espera = null;
				pararse();
				salir = t + 100;
			}
			if (ocupadaHasta <= t) {
				cara("guino", t + 60);
			}
		}
		Bocadillo.callar(voz.id, jugador);
		if (Presentacion.empezar(jugador)) {
			return;
		}
		String mision = Misiones.hablar(jugador, voz.id, true, true);
		Bocadillo.soltarPie(jugador);
		if (mision != null) {
			decir(jugador, Charla.rellenar(mision, jugador));
			return;
		}
		boolean espera = Bocadillo.espera(voz.id, jugador);
		MenuIvy.abrir(jugador);
		if (!espera && nivel != null && !PIEZAS.isEmpty()) {
			decir(jugador, Charla.responder(jugador, voz));
		}
	}
}
