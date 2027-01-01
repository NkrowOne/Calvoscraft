package gg.calvos.craft.ciudad;

import eu.pb4.polymer.virtualentity.api.VirtualEntityUtils;
import eu.pb4.polymer.virtualentity.api.data.InteractionEntityData;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Un tema que sube y baja mientras suena, con modpack y sin él. Minecraft no deja cambiar el volumen de un sonido ya empezado, pero lo oye más flojo cuanto más lejos está:
 * el sonido va en una entidad invisible que solo existe para ese jugador, siempre en su vertical, y aquí se acerca o se aleja. En la vertical, no se oye más por un oído que por el otro.
 * En Bedrock no sirve: Geyser deja el sonido donde empezó. Allí, un foco quieto y las distancias de `servidor/bedrock/sounds/sound_definitions.json`.
 */
public final class Altavoz {
	/** Lo más que se acerca: fuera del alcance de la mano y lo bastante alto para que, al andar, no se vaya a un oído. */
	private static final double CERCA = 6;
	/** Lo que tarda, en tics, en ir del silencio al máximo, por deprisa que se mueva el jugador: así no hay saltos al teletransportarse o al entrar por una puerta. */
	static final int TARDA = 50;
	private static final double QUIETO = 0.02;
	private static final List<Altavoz> TODOS = new ArrayList<>();

	/** @param alcance la «attenuation_distance» de ese sonido en sounds.json; @param maximo su volumen cuando está al máximo; @param principio con cuánto empieza, de 0 a 1 */
	record Voz(Holder<SoundEvent> tema, int alcance, float maximo, float principio) {
	}

	private final ServerPlayer jugador;
	private final ServerLevel nivel;
	private final int id = VirtualEntityUtils.requestEntityId(), alcance;
	private final ClientboundStopSoundPacket corte;
	private float ahora, destino, paso;
	private int queda = -1;
	private boolean suena = true;
	private Vec3 sitio;

	private Altavoz(ServerPlayer j, SoundSource canal, Voz v) {
		this.jugador = j;
		this.nivel = j.level();
		this.alcance = v.alcance;
		this.corte = new ClientboundStopSoundPacket(v.tema.value().location(), canal);
		this.ahora = this.destino = v.principio;
		this.paso = 1F / TARDA;
		this.sitio = this.donde();
	}

	/** De 0 a 1 según se avanza de un punto a otro, despacio al principio y al final. Vale en los dos sentidos: `cero` puede ser mayor que `uno`. */
	static float subida(double donde, double cero, double uno) {
		float p = (float) Mth.clamp((donde - cero) / (uno - cero), 0, 1);
		return p * p * (3 - 2 * p);
	}

	/** Empiezan todas en el mismo instante, también en el juego de quien las oye: así suenan juntas las partes de un mismo tema. */
	static List<Altavoz> poner(ServerPlayer j, SoundSource canal, List<Voz> voces) {
		List<Altavoz> nuevos = new ArrayList<>();
		List<Packet<? super ClientGamePacketListener>> entidades = new ArrayList<>(), sonidos = new ArrayList<>();
		for (Voz v : voces) {
			Altavoz a = new Altavoz(j, canal, v);
			nuevos.add(a);
			entidades.add(new ClientboundAddEntityPacket(a.id, UUID.randomUUID(), a.sitio.x, a.sitio.y, a.sitio.z, 0, 0, EntityTypes.INTERACTION, 0, Vec3.ZERO, 0));
			entidades.add(new ClientboundSetEntityDataPacket(a.id, List.of(SynchedEntityData.DataValue.create(InteractionEntityData.WIDTH, 0F), SynchedEntityData.DataValue.create(InteractionEntityData.HEIGHT, 0F))));
			// Más de 1 no: el juego lo recorta después de aplicar los ajustes del jugador, y su barra de volumen dejaría de notarse.
			float volumen = Math.min(1, v.maximo / (float) (1 - CERCA / v.alcance));
			sonidos.add(VirtualEntityUtils.createClientboundSoundEntityPacket(a.id, v.tema, canal, volumen, 1, 0));
		}
		entidades.addAll(sonidos);
		j.connection.send(new ClientboundBundlePacket(entidades));
		TODOS.addAll(nuevos);
		return nuevos;
	}

	/** Hacia dónde va su volumen, de 0 a 1. Llega poco a poco. */
	void volumen(float v) {
		this.volumen(v, TARDA);
	}

	/** @param tarda los tics en los que iría del silencio al máximo */
	void volumen(float v, int tarda) {
		if (this.queda < 0) {
			this.destino = Mth.clamp(v, 0, 1);
			this.paso = 1F / tarda;
		}
	}

	float volumen() {
		return this.ahora;
	}

	/** Si el jugador sigue oyéndolo, aunque sea a cero. */
	boolean suena() {
		return this.suena;
	}

	/** Baja hasta cero en esos tics y se quita. */
	void callar(int tics) {
		this.destino = 0;
		this.paso = Math.max(this.paso, this.ahora / Math.max(1, tics));
		this.acabar(tics);
	}

	/** Lo deja sonar como está y lo quita después de esos tics: para el final de un tema que ya se funde con el siguiente. */
	void acabar(int tics) {
		if (this.queda < 0 || tics < this.queda) {
			this.queda = tics;
		}
	}

	private Vec3 donde() {
		return new Vec3(this.jugador.getX(), this.jugador.getEyeY() + Mth.lerp(this.ahora, this.alcance, CERCA), this.jugador.getZ());
	}

	private boolean tick() {
		ServerPlayer hoy = this.nivel.getServer().getPlayerList().getPlayer(this.jugador.getUUID());
		if (hoy != this.jugador || hoy.level() != this.nivel) {
			// Se ha ido, ha reaparecido o está en otro mundo.
			this.suena = false;
			if (hoy != null) {
				hoy.connection.send(this.corte);
				hoy.connection.send(new ClientboundRemoveEntitiesPacket(this.id));
			}
		} else if (this.queda >= 0 && this.queda-- == 0) {
			this.suena = false;
			hoy.connection.send(new ClientboundRemoveEntitiesPacket(this.id));
		} else {
			this.ahora = Mth.approach(this.ahora, this.destino, this.paso);
			Vec3 nuevo = this.donde();
			if (nuevo.distanceToSqr(this.sitio) > QUIETO * QUIETO) {
				hoy.connection.send(VirtualEntityUtils.createMovePacket(this.id, this.sitio, nuevo, false, 0, 0));
				this.sitio = nuevo;
			}
		}
		return !this.suena;
	}

	/** Después de quienes deciden los volúmenes. */
	public static void tickTodos() {
		TODOS.removeIf(Altavoz::tick);
	}
}
