package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Cifras;
import gg.calvos.craft.ciudad.Globo;
import gg.calvos.craft.Marca;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Las máquinas grandes del Casino ({@link Megaloot}, {@link Veta}, {@link Caida}, {@link Cohete}, {@link Torre} y {@link Garra}) y lo que comparten: qué hace un clic, las cifras que flotan y las monedas que se ven. */
final class Maquinas {
	/** Desde dónde se puede jugar con el botón de la ventana, en bloques. */
	private static final double LEJOS = 7;
	/** Lo que tardan en subir las cifras, en tics, y cuánto suben. */
	private static final int CADA = 5;

	private static final List<Function<BlockPos, Consumer<ServerPlayer>>> TODAS = List.of(Megaloot::en, Veta::en, Caida::en, Cohete::en, Torre::en, Garra::en);
	private static final List<Cartel> CARTELES = new ArrayList<>();

	private Maquinas() {
	}

	/** Algo escrito que flota un rato. */
	private record Cartel(Runnable quitar, Consumer<Double> subir, int hasta, double sube) {
	}

	static Consumer<ServerPlayer> en(BlockPos p) {
		for (Function<BlockPos, Consumer<ServerPlayer>> f : TODAS) {
			Consumer<ServerPlayer> que = f.apply(p);
			if (que != null) {
				return que;
			}
		}
		return null;
	}

	static void tick(MinecraftServer s) {
		Megaloot.tick();
		Veta.tick();
		Caida.tick();
		Cohete.tick();
		Torre.tick();
		Garra.tick();
		int ahora = s.getTickCount();
		CARTELES.removeIf(c -> {
			if (ahora >= c.hasta) {
				c.quitar.run();
				return true;
			}
			if (c.sube > 0 && ahora % CADA == 0) {
				c.subir.accept(c.sube);
			}
			return false;
		});
	}

	/** Con un clic se juega. La primera vez, agachado o en la placa de los premios, se abre la ventana. */
	static void tocar(ServerPlayer j, String cual, boolean placa, Runnable jugar, Consumer<ServerPlayer> ventana) {
		if (placa || j.isShiftKeyDown() || !Parcelas.cuenta(j.getUUID()).maquinasVistas.contains(cual)) {
			Parcelas.cambiar(j.getUUID(), c -> c.maquinasVistas.add(cual));
			ventana.accept(j);
		} else {
			jugar.run();
		}
	}

	/** La que tiene más cerca de las que mira; si no mira a ninguna, la más cercana. Null si aún no hay ninguna. */
	static <M> M masCerca(ServerPlayer j, List<M> todas, Function<M, Vec3> donde) {
		return todas.stream().min(Comparator.comparingDouble(m -> {
			Vec3 va = donde.apply(m).subtract(j.position());
			return va.length() + (j.getLookAngle().dot(va) > 0 ? 0 : LEJOS); // A su espalda puede haber otra más cerca
		})).orElse(null);
	}

	/** Si está delante de ella. Si no, le dice que se acerque. @param cual con su artículo: «una Megaloot» */
	static boolean cerca(ServerPlayer j, Vec3 donde, String cual) {
		if (donde != null && donde.distanceTo(j.position()) < LEJOS) {
			return true;
		}
		j.sendSystemMessage(Texto.aviso("&eAcércate a " + cual + " y haz clic en ella."));
		return false;
	}

	/** Los premios de una máquina y el botón de jugar, igual que en las tragaperras. @param dibujo el de la cabecera, en textures/gui/suerte */
	static void ventana(ServerPlayer j, String titulo, String dibujo, List<DialogBody> cuerpo, int precio, String orden) {
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&6&l" + titulo), "v=1;maquina=" + dibujo), true, DialogAction.CLOSE, cuerpo, List.of(),
			List.of(Suerte.jugar(j, precio, Compras.rotulo("Jugar", precio), "&7Para volver a jugar, haz clic en la máquina", orden)),
			Ventanas.boton("Cerrar", "&7Para volver a ver los premios, haz clic en la placa de la máquina", 120, null), 1
		);
	}

	/** Lo que tiene el jugador, al lado del premio mayor. */
	static Ventanas.Cifra monedas(ServerPlayer j) {
		return new Ventanas.Cifra("Tus monedas", Texto.numero(Parcelas.cuenta(j.getUUID()).monedas)).con("monedas");
	}

	static void ensenar(ServerPlayer j, String texto) {
		j.sendSystemMessage(Texto.de(texto), true);
	}

	static ServerPlayer jugador(UUID id) {
		return nivel().getServer().getPlayerList().getPlayer(id);
	}

	static ServerLevel nivel() {
		return CalvosCraft.servidor().overworld();
	}

	/** Las monedas que se ganan o, en negativo, las que se pagan. */
	static void cifras(int monedas, float tamano, Vec3 p, float rumbo, int dura) {
		Cifras c = Cifras.poner(nivel(), monedas, tamano, p, rumbo);
		CARTELES.add(new Cartel(c::quitar, sube -> c.subir(sube, CADA), nivel().getServer().getTickCount() + dura, monedas < 0 ? 0.07 : 0.05));
	}

	/** Un aviso quieto. Para que en Bedrock se vea dibujado, tiene que estar en globos(), en herramientas/generar_bedrock.py. */
	static void cartel(String texto, float tamano, Vec3 p, float rumbo, int dura) {
		Globo g = Globo.aviso(nivel(), texto, tamano).fijo(rumbo).poner(nivel(), p.x, p.y, p.z);
		CARTELES.add(new Cartel(g::quitar, sube -> {
		}, nivel().getServer().getTickCount() + dura, 0));
	}

	/** Las monedas que se ven entrar al pagar. */
	static int entran(int apuesta) {
		return apuesta >= 50 ? 3 : 2;
	}

	/** Las que se ven caer: más, cuanto mayor es el premio. */
	static int caen(int monedas, int apuesta) {
		return Math.clamp(2 + Math.round(3.5 * Math.log(Math.max(1, (double) monedas / apuesta)) / Math.log(2)), 2, 26);
	}

	/** El tono de un sonido, en semitonos. */
	static float nota(double semitonos) {
		return (float) Math.pow(2, semitonos / 12.0);
	}
}
