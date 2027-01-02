package gg.calvos.craft.ciudad;

import gg.calvos.craft.juego.Servicios;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;

/** El robot de la puerta de Calvos Inc.: mira a quien pasa, lo saluda y vincula su cuenta de Discord con un clic. Su figura y sus movimientos salen de herramientas/criaturas/bot.py. */
final class RobotInc {
	/** Desde dónde mira a la gente, a qué distancia saluda y cuándo da por terminada la visita. */
	private static final double MIRA = 10, SALUDA = 6, SE_VA = 14;
	private static final double DESDE = 48;
	/** Lo que tarda en saludar a otro. */
	private static final int ENTRE_SALUDOS = 6 * 20;
	/** Lo que dice sale por encima del logotipo: así no tapa las monedas. */
	private static final double ENCIMA = 2.25;
	private static final Charla.Repertorio VOZ = new Charla.Repertorio();

	static {
		VOZ.id = "botones";
		VOZ.nombre = "El Botones";
	}

	private final ServerLevel nivel;
	private final double x, y, z;
	private final float giro;
	private Criatura figura;
	private int saludo;
	/** A quién ya ha saludado en esta visita. */
	private final Set<UUID> saludados = new HashSet<>();
	/** A quién se lo ha contado: una sola vez por conexión. */
	private final Set<Object> avisados = Collections.newSetFromMap(new WeakHashMap<>());

	RobotInc(ServerLevel nivel, double x, double y, double z, float giro) {
		this.nivel = nivel;
		this.x = x;
		this.y = y;
		this.z = z;
		this.giro = giro;
	}

	/** Cada tic. */
	void tick(int t) {
		if (t % 20 == 0) {
			boolean hay = this.nivel.getNearestPlayer(this.x, this.y, this.z, DESDE, false) != null && this.nivel.isPositionEntityTicking(BlockPos.containing(this.x, this.y, this.z));
			if (this.figura != null && (!hay || !this.figura.viva())) {
				this.figura.quitar();
				this.figura = null;
			}
			if (hay && this.figura == null) {
				this.figura = new Criatura(this.nivel, "bot", Vida.VECINO, this.x, this.y, this.z, this.giro).sinFarola();
			}
			this.saludados.removeIf(id -> !(this.nivel.getPlayerByUUID(id) instanceof ServerPlayer j) || j.distanceToSqr(this.x, this.y, this.z) > SE_VA * SE_VA);
		}
		if (this.figura == null) {
			return;
		}
		if (t % 5 == 0) {
			ServerPlayer j = this.cerca();
			this.figura.mirar(j);
			if (j != null && t >= this.saludo && this.figura.haciendo() == null && j.distanceToSqr(this.x, this.y, this.z) < SALUDA * SALUDA && this.saludados.add(j.getUUID())) {
				this.saludo = t + ENTRE_SALUDOS;
				String frase = this.avisados.contains(j.connection) ? null : Servicios.discord(j);
				if (frase == null) {
					this.figura.una("saluda", 1);
				} else {
					this.avisados.add(j.connection);
					this.figura.una("ofrece", 1);
					Bocadillo.decir(this.nivel, VOZ, this.x, this.z, alto -> this.y + ENCIMA, frase, j);
				}
			}
		}
		this.figura.tick();
	}

	private ServerPlayer cerca() {
		return this.nivel.getNearestPlayer(this.x, this.y, this.z, MIRA, e -> !e.isSpectator()) instanceof ServerPlayer j ? j : null;
	}

	/** Clic sobre él. Devuelve si era él. */
	boolean tocar(ServerPlayer j, Entity e) {
		if (this.figura == null || !this.figura.es(e)) {
			return false;
		}
		if (!Bocadillo.pulsado(j)) {
			Bocadillo.callar(VOZ.id, j);
			this.avisados.add(j.connection);
			this.figura.una("contento", 1);
			Bocadillo.sonido(j, this.figura.primera(), SoundEvents.NOTE_BLOCK_BIT.value(), 0.5F, 1.6F);
			Servicios.vincular(j);
		}
		return true;
	}
}
