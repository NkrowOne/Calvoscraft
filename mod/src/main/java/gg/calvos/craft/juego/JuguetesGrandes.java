package gg.calvos.craft.juego;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Criatura;
import gg.calvos.craft.ciudad.Maqueta;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** Los juguetes caros de Gus. La regla común está en {@link Suelto}; las tallas de Bedrock, en obras() de herramientas/generar_bedrock.py, tienen que ser las de aquí. */
final class JuguetesGrandes {
	private JuguetesGrandes() {
	}

	private static Quaternionf vuelta(float grados) {
		return new Quaternionf().rotateY(grados * Mth.DEG_TO_RAD);
	}

	// --- Platillo volante ----------------------------------------------------------------------------------------------------

	/** Con él en la mano va hacia donde se mira; con otra cosa, acompaña por encima. */
	static final class Platillo extends Suelto {
		private static final float ESCALA = 1.2F;
		private static final double DELANTE = 7, RAYO = 9;
		/** El rayo de Bedrock mide siempre lo mismo. */
		private static final double RAYO_BEDROCK = 3;
		private Vec3 p, v = Vec3.ZERO;
		private float rumbo;
		private Maqueta nave, rayo, charco;

		Platillo(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			this.p = this.mano().add(this.delante().scale(1.2)).add(0, 0.6, 0);
			if (this.techo(this.j.getEyePosition(), 2.5) < 2 || this.choca(this.j.getEyePosition(), this.p).getType() != HitResult.Type.MISS) {
				return "Aquí no tiene sitio para despegar";
			}
			this.rumbo = this.j.getYRot();
			this.piezas.add(this.nave = new Maqueta(this.nivel, "juguete/platillo", "juguete/platillo", this.p, this.rumbo, 0, Maqueta.forma(new Quaternionf(), ESCALA * 0.4F), 2));
			this.nave.forma(Maqueta.forma(new Quaternionf(), ESCALA), 14);
			this.piezas.add(this.rayo = new Maqueta(this.nivel, "juguete/rayo", "juguete/rayo_cristal", this.p, 0, 0, Maqueta.forma(new Quaternionf(), 0), 2).encendida().deFrente());
			this.piezas.add(this.charco = new Maqueta(this.nivel, "juguete/charco_cristal", "juguete/charco_cristal", this.p, 0, 0, Maqueta.forma(new Quaternionf(), 0), 2).encendida());
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.5F, 1.8F);
			return null;
		}

		private Vec3 delante() {
			return delante(this.j.getYRot());
		}

		@Override
		protected boolean seguir() {
			Vec3 ojos = this.j.getEyePosition(), va;
			if (this.enMano()) {
				HitResult h = this.choca(ojos, ojos.add(this.j.getLookAngle().scale(DELANTE + 1.5)));
				va = h.getLocation().subtract(this.j.getLookAngle().scale(1.5)).add(0, 0.6, 0);
			} else {
				va = ojos.add(this.delante().scale(-1.5)).add(0, Math.min(2.6, this.techo(ojos, 3.6) - 1), 0);
			}
			va = va.add(0, Math.sin(this.t * 0.08) * 0.2, 0);
			this.v = this.v.scale(0.86).add(va.subtract(this.p).scale(0.022));
			if (this.v.length() > 0.7) {
				this.v = this.v.normalize().scale(0.7);
			}
			Vec3 sigue = this.p.add(this.v);
			// Cerca de su dueño no atraviesa paredes; si se queda atrás, sí, para no perderse.
			if (this.p.distanceTo(ojos) < 13 && this.choca(this.p, sigue.add(this.v.scale(2))).getType() != HitResult.Type.MISS) {
				this.v = new Vec3(this.v.x * 0.2, Math.max(this.v.y, 0.12), this.v.z * 0.2);
				sigue = this.choca(this.p, this.p.add(this.v).add(0, 0.8, 0)).getType() == HitResult.Type.MISS ? this.p.add(this.v) : this.p;
			}
			this.p = sigue;
			if (this.t % 2 != 0) {
				return true;
			}
			this.rumbo += Mth.wrapDegrees(this.j.getYRot() - this.rumbo) * 0.12F;
			this.nave.ir(this.p, this.rumbo, 0);
			// Se inclina hacia donde va, visto desde su propio rumbo.
			double hacia = this.v.dot(delante(this.rumbo)), lado = this.v.dot(delante(this.rumbo + 90));
			if (this.t > 14) {
				this.nave.forma(Maqueta.forma(new Quaternionf().rotateZ((float) Math.clamp(lado * 1.3, -0.5, 0.5)).rotateX((float) Math.clamp(hacia * 1.3, -0.5, 0.5)), ESCALA), 3);
			}
			double alto = Math.min(RAYO, this.techoAbajo());
			Vec3 suelo = this.p.add(0, -alto + 0.03, 0);
			boolean llega = alto < RAYO - 0.05 && alto > 0.8;
			this.rayo.enBedrock(alto / 2 - RAYO_BEDROCK / 2 - 0.3, 0).ir(this.p.add(0, -alto / 2, 0), 0, 0);
			this.rayo.forma(Maqueta.forma(0, 0, 0, new Quaternionf(), 1.15F, (float) alto / 2, 1), 2);
			this.charco.ir(suelo, 0, 0);
			this.charco.forma(Maqueta.forma(new Quaternionf(), llega ? 1.1F : 0), 2);
			this.musica("platillo", this.nave, 0.55F);
			if (this.t % 6 == 0 && llega) {
				this.nivel.sendParticles(ParticleTypes.END_ROD, suelo.x, suelo.y + 0.2, suelo.z, 1, 0.5, 0.1, 0.5, 0.01);
			}
			return true;
		}

		private double techoAbajo() {
			return this.p.y - this.choca(this.p, this.p.add(0, -RAYO, 0)).getLocation().y;
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Bola de discoteca -----------------------------------------------------------------------------------------------------

	static final class Disco extends Suelto {
		private static final float ESCALA = 0.9F;
		private static final double ALTA = 4.2, BAJA = 2.2;
		/** Losas de tres bloques: de lado, una o dos. */
		private static final int GRANDE = 2;
		private Vec3 suelo, p;
		private Maqueta bola, focos, pista;
		private int losas;

		Disco(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected boolean musical() {
			return true;
		}

		@Override
		protected String empezar() {
			this.suelo = this.suelo(6);
			if (this.suelo == null) {
				return "Mira al suelo donde quieras la pista";
			}
			if (this.ajeno(this.suelo)) {
				return "No puedes montar la discoteca en la parcela de otro jugador";
			}
			double alto = Math.min(ALTA, this.techo(this.suelo.add(0, 0.1, 0), ALTA + 0.7) - 0.6);
			if (alto < BAJA) {
				return "El techo es demasiado bajo";
			}
			this.p = this.suelo.add(0, alto, 0);
			this.losas = this.llano(GRANDE * 1.5 - 0.1) ? GRANDE : this.llano(1.4) ? 1 : 0;
			this.piezas.add(this.bola = new Maqueta(this.nivel, "juguete/bola", "juguete/bola", this.p, 0, 0, Maqueta.forma(new Quaternionf(), ESCALA), 2).encendida());
			this.piezas.add(this.focos = new Maqueta(this.nivel, "juguete/focos_cristal", "juguete/focos_cristal", this.p, 0, 0, Maqueta.forma(new Quaternionf(), 1.9F), 2).encendida());
			if (this.losas > 0) {
				// En Bedrock solo está dibujada la grande.
				this.piezas.add(this.pista = new Maqueta(this.nivel, "juguete/pista_a", this.losas == GRANDE ? "juguete/pista_a" : null, this.suelo.add(0, 0.03, 0), 0, 0, Maqueta.forma(new Quaternionf(), this.losas), 0).encendida());
			}
			this.nivel.playSound(null, BlockPos.containing(this.p), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1, 1);
			return null;
		}

		/** Si el suelo es liso y está despejado hasta ahí. */
		private boolean llano(double radio) {
			for (double x = -radio; x <= radio + 0.01; x += radio / 2) {
				for (double z = -radio; z <= radio + 0.01; z += radio / 2) {
					HitResult h = this.choca(this.suelo.add(x, 0.45, z), this.suelo.add(x, -0.5, z));
					if (h.getType() == HitResult.Type.MISS || Math.abs(h.getLocation().y - this.suelo.y) > 0.02) {
						return false;
					}
				}
			}
			return true;
		}

		@Override
		protected boolean seguir() {
			if (this.t % 2 == 0) {
				this.bola.enBedrock(0, this.t * 1.5F).ir(this.p, 0, 0);
				this.bola.forma(Maqueta.forma(vuelta(this.t * 1.5F), ESCALA), 2);
				this.focos.enBedrock(0, -this.t * 2.5F).ir(this.p, 0, 0);
				this.focos.forma(Maqueta.forma(vuelta(-this.t * 2.5F), 1.9F + 0.15F * (float) Math.sin(this.t * 0.314)), 2);
			}
			// Las losas cambian con el ritmo.
			if (this.pista != null && this.t % 10 == 0) {
				int n = this.t / 10;
				String cual = "juguete/pista_" + (n % 2 == 0 ? "a" : "b");
				this.pista.modelo(cual, cual);
				this.pista.enBedrock(0, n / 2 % 4 * 90).ir(this.suelo.add(0, 0.03, 0), 0, 0);
				this.pista.forma(Maqueta.forma(vuelta(n / 2 % 4 * 90), this.losas), 0);
			}
			this.musica("disco", this.bola, 1);
			return true;
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Dragón de papel ----------------------------------------------------------------------------------------------------------

	/** La cabeza vuela en círculos sobre su dueño, y cada tramo del cuerpo pasa por donde pasó ella, ondeando como en un desfile. */
	static final class Dragon extends Suelto {
		private static final float ESCALA = 2;
		private static final int TRAMOS = 10;
		/** Lo que hay de una pieza a la siguiente, y de la cabeza a la primera. */
		private static final double PASO = 0.98, CUELLO = 1.15;
		private static final double RADIO = 4, ALTURA = 4.2, VUELA = 0.3;
		/** Cada cuántos tics echa confeti, y en cuál. */
		private static final int CONFETI = 90, TOCA = 60;
		/** La ola que recorre el cuerpo: cuánto sube, cuánto se aparta hacia los lados, lo que avanza en cada tic y lo que va de un tramo al siguiente. */
		private static final double SUBE = 0.20, APARTA = 0.13, ONDEA = 0.23, DESFASE = 0.85;
		/** Los grados que da de sí el coletazo. */
		private static final float COLEA = 20;
		private final ArrayDeque<Vec3> camino = new ArrayDeque<>();
		private Criatura cabeza;
		private Vec3 p, centro;
		private float rumbo, cabeceo;
		private double angulo;

		Dragon(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			Vec3 ojos = this.j.getEyePosition();
			if (this.techo(ojos, 4) < 3.9) {
				return "Aquí no hay altura para que vuele";
			}
			this.centro = ojos;
			this.p = this.mano().add(0, 0.6, 0);
			this.rumbo = this.j.getYRot();
			this.cabeceo = -40;
			this.angulo = (this.j.getYRot() + 90) * Mth.DEG_TO_RAD;
			this.cabeza = new Criatura(this.nivel, "dragon_papel", null, this.p.x, this.p.y, this.p.z, this.rumbo).entera().lejos(2);
			for (int k = 0; k <= TRAMOS; k++) {
				String cual = k < TRAMOS ? "juguete/dragon_tramo" : "juguete/dragon_cola";
				this.piezas.add(new Maqueta(this.nivel, cual, cual, this.p, this.rumbo, this.cabeceo, Maqueta.forma(new Quaternionf(), 0), 3));
			}
			this.camino.add(this.p);
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 0.6F, 1.5F);
			return null;
		}

		@Override
		protected boolean seguir() {
			Vec3 ojos = this.j.getEyePosition();
			this.centro = this.centro.lerp(ojos, 0.08);
			double hueco = Math.max(1.2, Math.min(ALTURA, this.techo(ojos, ALTURA + 1.5) - 1.5));
			// La cabeza persigue un punto que da vueltas por delante de ella: la curva sale suave aunque su dueño corra.
			this.angulo += VUELA / RADIO;
			Vec3 va = this.centro.add(-Math.sin(this.angulo) * RADIO, hueco + Math.sin(this.angulo * 2.3) * 0.7, Math.cos(this.angulo) * RADIO), falta = va.subtract(this.p);
			this.rumbo += Math.clamp(Mth.wrapDegrees(rumbo(falta) - this.rumbo), -9, 9);
			this.cabeceo += Math.clamp(Math.clamp(cabeceo(falta), -55, 55) - this.cabeceo, -4, 4);
			this.p = this.p.add(Vec3.directionFromRotation(this.cabeceo, this.rumbo).scale(Math.clamp(falta.length() * 0.2, 0.18, 0.75)));
			this.camino.addFirst(this.p);
			if (this.t % CONFETI == TOCA - Math.round(this.cabeza.esqueleto().marca("ruge", "golpe") * 20)) {
				this.cabeza.una("ruge", 1);
			}
			this.cabeza.llevar(this.p.x, this.p.y, this.p.z, this.rumbo);
			this.cabeza.tick();
			if (this.t % 2 != 0) {
				return true;
			}
			this.cuerpo();
			if (this.t % CONFETI == TOCA) {
				Vec3 boca = this.p.add(Vec3.directionFromRotation(this.cabeceo, this.rumbo).scale(1.8));
				Armas.confeti(this.nivel, boca, 45, 0.45);
				this.nivel.sendParticles(ParticleTypes.FIREWORK, boca.x, boca.y, boca.z, 10, 0.2, 0.2, 0.2, 0.08);
				this.nivel.playSound(null, boca.x, boca.y, boca.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.9F, 1.4F);
			}
			return true;
		}

		private void cuerpo() {
			Iterator<Vec3> sigue = this.camino.iterator();
			Vec3 antes = sigue.next(), pieza = this.p;
			double andado = 0, toca = CUELLO;
			int k = 0, usados = 1;
			while (sigue.hasNext() && k < this.piezas.size()) {
				Vec3 b = sigue.next();
				usados++;
				double largo = antes.distanceTo(b);
				while (k < this.piezas.size() && andado + largo >= toca) {
					// Junto a la cabeza va quieto; cuanto más atrás, más ondea.
					double ola = this.t * ONDEA - k * DESFASE, cuanto = Math.min(1, (k + 1) / 4.0);
					Vec3 va = antes.subtract(b), q = antes.lerp(b, largo < 1.0E-6 ? 0 : (toca - andado) / largo)
						.add(delante(rumbo(va) + 90).scale(APARTA * cuanto * Math.sin(ola * 0.7))).add(0, SUBE * cuanto * Math.sin(ola), 0), mira = pieza.subtract(q);
					Maqueta m = this.piezas.get(k);
					m.ir(q, rumbo(mira) + (k == TRAMOS ? COLEA * (float) Math.sin(ola + 0.6) : 0), cabeceo(mira));
					// Van saliendo de la mano de uno en uno.
					m.forma(Maqueta.forma(new Quaternionf(), ESCALA), 4);
					pieza = q;
					toca += PASO;
					k++;
				}
				andado += largo;
				antes = b;
			}
			while (this.camino.size() > usados + 4) {
				this.camino.removeLast();
			}
		}

		@Override
		protected boolean perdido() {
			return super.perdido() || !this.cabeza.viva();
		}

		@Override
		protected void alTerminar() {
			this.cabeza.quitar();
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Disfraz de dinosaurio ------------------------------------------------------------------------------------------------------

	/** Lo dibuja {@link Espalda}, que es quien pone cosas en el cuerpo de los jugadores. */
	static final class Disfraz extends Suelto {
		private int ruge;

		Disfraz(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected String empezar() {
			sonar(this.nivel, this.j.position().add(0, 1, 0), "hinchar", 1, 1, SoundEvents.PUFFER_FISH_BLOW_UP, 0.8F);
			Espalda.gesto(this.j, "hincha");
			this.ruge = 30;
			decir(this.j, Bedrock.es(this.j) ? "&fAgáchate y úsalo para &erugir" : "&fAgachado, clic derecho para &erugir");
			return null;
		}

		@Override
		protected boolean seguir() {
			return true;
		}

		@Override
		protected boolean clic() {
			if (!this.j.isShiftKeyDown()) {
				return false;
			}
			if (this.t >= this.ruge) {
				this.ruge = this.t + 60;
				Espalda.gesto(this.j, "ruge");
				sonar(this.nivel, this.j.getEyePosition(), "rugido", 1, 0.96F + this.nivel.getRandom().nextFloat() * 0.08F, SoundEvents.RAVAGER_ROAR, 1.3F);
			}
			return true;
		}

		@Override
		protected void alTerminar() {
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 0.8F, 0.7F);
		}

		@Override
		protected Vec3 donde() {
			return this.j.position();
		}
	}

	static boolean disfrazado(UUID id) {
		return Suelto.de(id) instanceof Disfraz;
	}

	// --- Tiovivo -----------------------------------------------------------------------------------------------------------------------

	static final class Tiovivo extends Suelto {
		private static final float ESCALA = 2.4F, PUNTO = ESCALA / 16;
		private static final int CABALLOS = 4;
		/** En puntos de la escultura (tiovivo() en esculpir_juguetes.py): dónde apoya, la altura de los caballos, a qué distancia del centro van y dónde tienen la silla. */
		private static final float BASE = 17.4F, CABALLO = -5, LEJOS_DEL_CENTRO = 10.2F, SILLA = 2;
		private static final float GRADOS = 2;
		private static final double ANCHO = 2.7, ALTO = 5.6;
		private Vec3 suelo, p;
		private Maqueta carrusel;
		private final Criatura[] caballos = new Criatura[CABALLOS];
		private final Entity[] zonas = new Entity[CABALLOS];
		private final ServerPlayer[] montados = new ServerPlayer[CABALLOS];
		/** En Bedrock no se va sentado en una maqueta: su asiento es una pieza invisible aparte. */
		private final Entity[] asientos = new Entity[CABALLOS];

		Tiovivo(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
		}

		@Override
		protected boolean musical() {
			return true;
		}

		@Override
		protected String empezar() {
			Vec3 ojos = this.j.getEyePosition(), lejos = ojos.add(delante(this.j.getYRot()).scale(4.5));
			HitResult h = this.choca(lejos.add(0, 0.5, 0), lejos.add(0, -5, 0));
			if (h.getType() == HitResult.Type.MISS || this.choca(ojos, lejos).getType() != HitResult.Type.MISS) {
				return "Colócate frente a un suelo despejado";
			}
			this.suelo = h.getLocation();
			if (this.ajeno(this.suelo)) {
				return "No puedes colocarlo en la parcela de otro jugador";
			}
			for (int k = 0; k < 4; k++) {
				Vec3 q = this.suelo.add(delante(45 + 90 * k).scale(1.8));
				if (this.choca(q.add(0, 0.5, 0), q.add(0, -0.6, 0)).getType() == HitResult.Type.MISS) {
					return "El suelo tiene que ser llano";
				}
			}
			if (!this.cabe(this.suelo, ANCHO, ALTO)) {
				return "Aquí no cabe: necesita cinco bloques de lado y seis de alto";
			}
			this.p = this.suelo.add(0, BASE * PUNTO, 0);
			this.piezas.add(this.carrusel = new Maqueta(this.nivel, "juguete/tiovivo", "juguete/tiovivo", this.p, 0, 0, Maqueta.forma(new Quaternionf(), ESCALA), 2));
			for (int k = 0; k < CABALLOS; k++) {
				Vec3 q = this.caballo(k);
				this.caballos[k] = new Criatura(this.nivel, "caballo" + k, null, q.x, q.y, q.z, 90 * k + 90).entera().lejos(2);
				this.zonas[k] = Maqueta.zona(this.nivel, q.add(0, -0.9, 0), 1.1F, 1.6F, ETIQUETA, x -> true);
			}
			this.nivel.playSound(null, BlockPos.containing(this.p), SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 1, 0.8F);
			decir(this.j, "&fHaz &e" + (Bedrock.es(this.j) ? "clic" : "clic derecho") + " &fen un caballo para montar");
			return null;
		}

		private float gira() {
			return this.t * GRADOS;
		}

		private Vec3 caballo(int k) {
			double sube = Math.sin(this.t * 0.08 + k * Math.PI / 2) * 1.6;
			return this.p.add(delante(this.gira() + 90 * k).scale(LEJOS_DEL_CENTRO * PUNTO)).add(0, (CABALLO + SILLA + sube) * PUNTO, 0);
		}

		@Override
		protected boolean seguir() {
			for (int k = 0; k < CABALLOS; k++) {
				if (this.montados[k] != null && (this.montados[k].getVehicle() != this.asientos[k] || this.montados[k].hasDisconnected())) {
					this.libre(k);
				}
			}
			for (int k = 0; k < CABALLOS; k++) {
				Vec3 q = this.caballo(k);
				this.caballos[k].llevar(q.x, q.y, q.z, this.gira() + 90 * k + 90);
				this.caballos[k].tick();
			}
			if (this.t % 2 == 0) {
				this.carrusel.ir(this.p, this.gira(), 0);
				for (int k = 0; k < CABALLOS; k++) {
					Vec3 q = this.caballo(k);
					this.zonas[k].setPos(q.add(0, -0.9, 0));
					this.zonas[k].needsSync = true;
					if (this.montados[k] != null) {
						this.montados[k].resetFallDistance();
						if (this.asientos[k] != this.caballos[k].silla()) {
							this.asientos[k].setPos(q);
							this.asientos[k].needsSync = true;
						}
					}
				}
			}
			this.musica("tiovivo", this.carrusel, 1);
			return true;
		}

		/** Montado no se recoge: el clic con el que se sube a un caballo ya lleva el juguete en la mano. */
		@Override
		protected boolean clic() {
			boolean montado = Arrays.asList(this.montados).contains(this.j);
			if (montado) {
				decir(this.j, "&fBaja del caballo para recoger el tiovivo");
			}
			return montado;
		}

		@Override
		protected void tocar(ServerPlayer quien, Entity zona, boolean golpe) {
			int k = List.of(this.zonas).indexOf(zona);
			if (k < 0 || quien.isPassenger() || golpe && !Bedrock.es(quien)) {
				return;
			}
			if (this.montados[k] != null) {
				decir(quien, "&cEse caballo está ocupado");
				return;
			}
			boolean aparte = Bedrock.es(quien) || !PaqueteRecursos.tiene(quien);
			this.asientos[k] = aparte ? Maqueta.asiento(this.nivel, this.caballo(k)) : this.caballos[k].silla();
			if (!quien.startRiding(this.asientos[k], true, false)) {
				if (aparte) {
					this.asientos[k].discard();
				}
				return;
			}
			this.montados[k] = quien;
			decir(quien, "&f" + (Bedrock.es(quien) ? "&eAgáchate" : "Pulsa &eShift") + " &fpara bajar");
			this.caballos[k].una("relincha", 1);
			this.nivel.playSound(null, quien.blockPosition(), SoundEvents.HORSE_SADDLE.value(), SoundSource.PLAYERS, 0.8F, 1.1F);
		}

		private void libre(int k) {
			ServerPlayer q = this.montados[k];
			this.montados[k] = null;
			if (this.asientos[k] != this.caballos[k].silla()) {
				this.asientos[k].discard();
			}
			q.resetFallDistance();
		}

		@Override
		protected List<Entity> zonas() {
			return List.of(this.zonas);
		}

		@Override
		protected boolean perdido() {
			return super.perdido() || !Arrays.stream(this.caballos).allMatch(Criatura::viva);
		}

		@Override
		protected void alTerminar() {
			for (int k = 0; k < CABALLOS; k++) {
				ServerPlayer q = this.montados[k];
				if (q != null) {
					if (q.getVehicle() == this.asientos[k]) {
						q.stopRiding();
						// De pie, en el suelo de donde estaba montado.
						q.teleportTo(q.getX(), this.suelo.y + 0.05, q.getZ());
					}
					this.libre(k);
				}
				this.zonas[k].discard();
				this.caballos[k].quitar();
			}
			this.nivel.sendParticles(ParticleTypes.POOF, this.p.x, this.p.y - 1, this.p.z, 30, 1.4, 1.2, 1.4, 0.03);
		}

		@Override
		protected Vec3 donde() {
			return this.p;
		}
	}

	// --- Detonador ----------------------------------------------------------------------------------------------------------------------

	/** Quince segundos de fuegos artificiales de verdad, y el nombre de su dueño escrito en el cielo. Ni dañan ni queman. */
	static final class Detonador extends Suelto {
		private static final int NOMBRE = 100, SE_APAGA = 280, FINAL = 262, DURA = 300, RECARGA = 60 * 20;
		private static final double LEJOS_DE_EL = 26, ALTO = 14;
		private static final int[] COLORES = {0xFF4D6D, 0xFFC93C, 0x4CC9F0, 0xB388FF, 0x7CF29A, 0xFF8A3D, 0xFFFFFF};
		private static final int DORADO = 0xFFD54A, ROSA = 0xFF6FB5, CIELO = 0x6FD6FF;
		/** Lo que mide un punto de las letras con escala 1. */
		private static final float PUNTO = 0.025F;
		private static final FontDescription LETRAS = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "cielo"));
		private static final JsonObject DIBUJOS = Boceto.json("letras_cielo.json");
		private static final Map<UUID, Integer> CARGAN = new HashMap<>();

		private final float rumbo;
		private final Vec3 centro;
		private final String nombre;
		private final float escala;
		private Display.TextDisplay letrero;

		Detonador(ServerPlayer j, Feria.Objeto o) {
			super(j, o);
			this.rumbo = j.getYRot();
			this.centro = j.position().add(delante(this.rumbo).scale(LEJOS_DE_EL)).add(0, ALTO, 0);
			this.nombre = j.getScoreboardName().toUpperCase(Locale.ROOT);
			this.escala = Math.min(16, 28 / (this.nombre.length() * 6 * PUNTO));
		}

		@Override
		protected String empezar() {
			int ahora = this.nivel.getServer().getTickCount(), falta = CARGAN.getOrDefault(this.j.getUUID(), 0) - ahora;
			if (falta > 0) {
				return "Se está cargando: faltan " + (falta + 19) / 20 + " segundos";
			}
			if (!this.nivel.canSeeSky(BlockPos.containing(this.j.getEyePosition()))) {
				return "Necesitas cielo abierto para los fuegos artificiales";
			}
			CARGAN.values().removeIf(x -> x < ahora);
			CARGAN.put(this.j.getUUID(), ahora + RECARGA);
			sonar(this.nivel, this.j.getEyePosition(), "palanca", 1, 1, SoundEvents.LEVER_CLICK, 0.6F);
			this.nivel.playSound(null, this.j.blockPosition(), SoundEvents.TNT_PRIMED, SoundSource.PLAYERS, 0.7F, 1.2F);
			return null;
		}

		@Override
		protected boolean seguir() {
			var azar = this.nivel.getRandom();
			if (this.t >= 14 && this.t < NOMBRE - 20 && this.t % 7 == 0) {
				this.cohete((azar.nextDouble() - 0.5) * 26, azar.nextInt(5), 0.62 + azar.nextDouble() * 0.2);
			}
			if (this.t == NOMBRE - Cohete.SUBE) {
				for (int k = -2; k <= 2; k++) {
					this.cohete(k * 5, 1, 0.72);
				}
			}
			if (this.t == NOMBRE) {
				this.letrero = Maqueta.letrero(this.nivel, this.escrito(0), this.centro, this.escala, true);
			}
			if (this.letrero != null && this.t % 3 == 0) {
				this.letrero.setText(this.escrito(this.t - NOMBRE));
				int queda = SE_APAGA - this.t;
				this.letrero.setTextOpacity((byte) (queda > 20 ? 255 : Math.max(8, queda * 12)));
				if (queda <= 0) {
					this.letrero.discard();
					this.letrero = null;
				}
			}
			if (this.t >= NOMBRE && this.t < SE_APAGA - 30 && (this.t - NOMBRE) % 25 == 0) {
				this.puntos();
			}
			if (this.t > NOMBRE + 10 && this.t < FINAL - 30 && this.t % 16 == 0) {
				// A los lados, para no tapar las letras.
				this.cohete((this.t / 16 % 2 == 0 ? 1 : -1) * (13 + azar.nextDouble() * 5), azar.nextInt(5), 0.6 + azar.nextDouble() * 0.2);
			}
			if (this.t == FINAL - Cohete.SUBE || this.t == FINAL - Cohete.SUBE + 8) {
				for (int k = -3; k <= 3; k++) {
					this.cohete(k * 4.5, k % 2 == 0 ? 1 : 4, 0.66 + (k & 1) * 0.12);
				}
			}
			return this.t < DURA;
		}

		/** Un color para cada letra, que corre por el nombre. */
		private Component escrito(int cuando) {
			MutableComponent todo = Component.empty();
			for (int k = 0; k < this.nombre.length(); k++) {
				double f = (Math.sin(k * 0.55 - cuando * 0.09) + 1) / 2;
				int color = f < 0.5 ? mezcla(DORADO, ROSA, f * 2) : mezcla(ROSA, CIELO, f * 2 - 1);
				// Van apareciendo de izquierda a derecha.
				String letra = cuando >= k * 3 ? this.nombre.substring(k, k + 1) : " ";
				todo.append(Component.literal(DIBUJOS.has(letra) || letra.equals(" ") ? letra : "?").withStyle(s -> s.withColor(color).withFont(LETRAS)));
			}
			return todo;
		}

		private static int mezcla(int a, int b, double f) {
			int c = 0;
			for (int k = 0; k <= 16; k += 8) {
				c |= (int) Math.round((a >> k & 255) * (1 - f) + (b >> k & 255) * f) << k;
			}
			return c;
		}

		/** Quien no puede ver esas letras las ve hechas de luces. */
		private void puntos() {
			List<ServerPlayer> ellos = this.nivel.players().stream().filter(q -> (Bedrock.es(q) || !PaqueteRecursos.tiene(q)) && q.distanceToSqr(this.j) < 96 * 96).toList();
			if (ellos.isEmpty()) {
				return;
			}
			double paso = PUNTO * this.escala, ancho = (this.nombre.length() * 6 - 1) * paso;
			Vec3 derecha = delante(this.rumbo + 90);
			for (int k = 0; k < this.nombre.length(); k++) {
				JsonArray filas = DIBUJOS.getAsJsonArray(this.nombre.substring(k, k + 1));
				for (int y = 0; filas != null && y < filas.size(); y++) {
					String fila = filas.get(y).getAsString();
					for (int x = 0; x < fila.length(); x++) {
						if (fila.charAt(x) == '#') {
							Vec3 q = this.centro.add(derecha.scale((k * 6 + x) * paso - ancho / 2)).add(0, (7 - y) * paso, 0);
							ellos.forEach(quien -> this.nivel.sendParticles(quien, ParticleTypes.END_ROD, true, true, q.x, q.y, q.z, 1, 0, 0, 0, 0));
						}
					}
				}
			}
		}

		private void cohete(double lado, int forma, double sube) {
			var azar = this.nivel.getRandom();
			int a = COLORES[azar.nextInt(COLORES.length)], b = COLORES[azar.nextInt(COLORES.length)];
			Vec3 sale = this.j.position().add(delante(this.rumbo).scale(LEJOS_DE_EL * 0.62 + azar.nextDouble() * 5)).add(delante(this.rumbo + 90).scale(lado * 0.6));
			sale = sale.add(0, 1, 0);
			Vec3 v = delante(this.rumbo + 90).scale(lado * 0.4 / Cohete.SUBE).add(0, sube, 0);
			this.nivel.addFreshEntity(new Cohete(this.nivel, sale, v, new FireworkExplosion(FireworkExplosion.Shape.values()[forma], IntList.of(a, b), IntList.of(b), forma == 1 || azar.nextBoolean(), azar.nextInt(3) == 0)));
		}

		/** Mientras dura, la palanca no hace nada. */
		@Override
		protected boolean clic() {
			return true;
		}

		@Override
		protected void alTerminar() {
			if (this.letrero != null) {
				this.letrero.discard();
			}
		}

		@Override
		protected Vec3 donde() {
			return this.j.position();
		}
	}

	/** Un cohete suelto. @param forma la de {@link FireworkExplosion.Shape}; @param colores los de la explosión y, el último, el que deja al apagarse */
	static void cohete(ServerLevel nivel, Vec3 p, Vec3 v, int forma, int... colores) {
		nivel.addFreshEntity(new Cohete(nivel, p, v, new FireworkExplosion(FireworkExplosion.Shape.values()[forma], IntList.of(colores), IntList.of(colores[colores.length - 1]), true, forma == 1)));
	}

	/** Un cohete que estalla cuando le toca, sin hacer daño a nadie. */
	private static final class Cohete extends FireworkRocketEntity {
		static final int SUBE = 30;
		private static final byte ESTALLA = 17;
		private int vive;

		Cohete(ServerLevel nivel, Vec3 p, Vec3 v, FireworkExplosion como) {
			super(nivel, carga(como), p.x, p.y, p.z, true);
			this.setDeltaMovement(v);
		}

		private static ItemStack carga(FireworkExplosion como) {
			ItemStack i = new ItemStack(Items.FIREWORK_ROCKET);
			i.set(DataComponents.FIREWORKS, new Fireworks(2, new ArrayList<>(List.of(como))));
			return i;
		}

		@Override
		public void tick() {
			if (this.vive++ == 0) {
				this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 3, 1);
			}
			this.setPos(this.position().add(this.getDeltaMovement()));
			if (this.vive >= SUBE) {
				this.level().broadcastEntityEvent(this, ESTALLA);
				this.discard();
			}
		}

		@Override
		public boolean shouldBeSaved() {
			return false;
		}
	}
}
