package gg.calvos.craft.ciudad;

import com.mojang.authlib.GameProfile;
import eu.pb4.polymer.virtualentity.api.ElementHolder;
import eu.pb4.polymer.virtualentity.api.elements.AbstractElement;
import eu.pb4.polymer.virtualentity.api.elements.SimpleEntityElement;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.mixin.ItemEntityAccessor;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

/** Lo que lleva encima una tumba en Bedrock: la cabeza de su dueño y dos de sus objetos. La lápida es un bloque (ver Tumbas); en Java, todo sale de herramientas/generar_tumba.py. */
public final class TumbaBedrock {
	/** Quien dibuja las cabezas: lo pone la extensión de Geyser. */
	public interface Cabezas {
		void poner(UUID jugador, UUID cual, Vec3 pie, float rumbo, UUID dueno, String piel);

		void quitar(UUID jugador, UUID cual);
	}

	public static volatile Cabezas cabezas;
	/** Sobre la losa, y sobre la tierra de delante. En dieciseisavos desde el centro del suelo; la z crece hacia delante. */
	private static final Vec3 CABEZA = new Vec3(0, 14.2, -5.4);
	private static final Vec3[] OBJETOS = {new Vec3(3.2, 2.2, 5), new Vec3(-3.4, 2.2, 5.6)};

	private TumbaBedrock() {
	}

	private static Vec3 sitio(Vec3 p, float rumbo) {
		return new Vec3(p.x / 16, p.y / 16 - 0.5, p.z / 16).yRot((float) Math.toRadians(-rumbo));
	}

	/** @param rumbo hacia dónde mira la tumba */
	public static void poner(ElementHolder tumba, float rumbo, ResolvableProfile dueno, boolean protegida, List<ItemStack> objetos) {
		// Sin protección lleva una calavera, que es parte del bloque.
		if (protegida && dueno != null) {
			tumba.addElement(new Cabeza(dueno, rumbo));
		}
		for (int i = 0; i < Math.min(objetos.size(), OBJETOS.length); i++) {
			if (!objetos.get(i).isEmpty()) {
				Objeto o = new Objeto(objetos.get(i).copyWithCount(1), Bedrock::es);
				o.setOffset(sitio(OBJETOS[i], rumbo));
				tumba.addElement(o);
			}
		}
	}

	/** Un objeto suelto, que Bedrock ya sabe dibujar. No es de verdad: no se puede recoger. */
	public static final class Objeto extends SimpleEntityElement {
		/** @param quienes a quiénes se les enseña */
		public Objeto(ItemStack objeto, Predicate<ServerPlayer> quienes) {
			super(EntityTypes.ITEM);
			this.syncedData.set(ItemEntityAccessor.objeto(), objeto);
			this.setNoGravity(true);
			this.setVisibilityPredicate(quienes);
		}
	}

	private static final class Cabeza extends AbstractElement {
		private final UUID id = UUID.randomUUID();
		private final ResolvableProfile dueno;
		private final float rumbo;

		Cabeza(ResolvableProfile dueno, float rumbo) {
			this.dueno = dueno;
			this.rumbo = rumbo;
			this.setOffset(sitio(CABEZA, rumbo));
		}

		@Override
		public IntList getEntityIds() {
			return IntList.of();
		}

		@Override
		public void startWatching(ServerPlayer j, Consumer<Packet<ClientGamePacketListener>> envio) {
			Cabezas c = cabezas;
			if (c == null || !Bedrock.es(j)) {
				return;
			}
			UUID jugador = j.getUUID();
			Vec3 pie = this.getCurrentPos();
			var servicios = CalvosCraft.servidor().services();
			this.dueno.resolveProfile(servicios.profileResolver()).thenAcceptAsync(p -> {
				// Puede haberse ido mientras llegaba.
				if (this.getHolder() != null && this.getHolder().getWatchingPlayers().contains(j.connection)) {
					var piel = servicios.sessionService().getTextures(p).skin();
					c.poner(jugador, this.id, pie, this.rumbo, id(p), piel == null ? null : piel.getUrl());
				}
			}, CalvosCraft.servidor());
		}

		private static UUID id(GameProfile p) {
			return p.id();
		}

		@Override
		public void stopWatching(ServerPlayer j, Consumer<Packet<ClientGamePacketListener>> envio) {
			Cabezas c = cabezas;
			if (c != null && Bedrock.es(j)) {
				c.quitar(j.getUUID(), this.id);
			}
		}

		@Override
		public void notifyMove(Vec3 antes, Vec3 ahora, Vec3 cuanto) {
		}

		@Override
		public void tick() {
		}
	}
}
