package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Plano;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.world.level.storage.LevelResource;

/** Cómo es la zona de una parcela: cuántas de las que tiene cerca están ocupadas y cuántos de esos vecinos siguen jugando. */
record Vecindad(int cerca, int ocupadas, int vecinos, int activos) {
	/** Los bloques entre dos parcelas para que sean vecinas: con estos, cada una tiene de 2 a 11. */
	private static final int ALCANCE = 40;
	private static final long SEMANA = 7L * 24 * 60 * 60 * 1000;

	/** @param quien el que mira: él no es su propio vecino */
	static Vecindad de(Plano.Parcela p, UUID quien) {
		List<Plano.Parcela> cerca = Plano.PARCELAS.stream().filter(o -> o != p && distancia(o, p) <= ALCANCE).toList();
		Set<UUID> vecinos = new HashSet<>();
		int ocupadas = 0;
		for (Plano.Parcela o : cerca) {
			Parcelas.Titulo t = Parcelas.titulo(o.id());
			if (t != null) {
				ocupadas++;
				vecinos.add(t.dueno);
			}
		}
		vecinos.remove(quien);
		return new Vecindad(cerca.size(), ocupadas, vecinos.size(), (int) vecinos.stream().filter(Vecindad::activo).count());
	}

	private static int distancia(Plano.Parcela a, Plano.Parcela b) {
		return Math.max(Math.max(a.minX() - b.maxX(), b.minX() - a.maxX()), Math.max(a.minZ() - b.maxZ(), b.minZ() - a.maxZ())) - 1;
	}

	/** Si está dentro o ha entrado en los últimos siete días: su archivo se guarda al salir. */
	private static boolean activo(UUID id) {
		var servidor = CalvosCraft.servidor();
		Path archivo = servidor.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat");
		try {
			return servidor.getPlayerList().getPlayer(id) != null || Files.getLastModifiedTime(archivo).toMillis() > System.currentTimeMillis() - SEMANA;
		} catch (java.io.IOException e) {
			return false;
		}
	}

	/** Muy transitada, con tres vecinos o más que sigan jugando, al menos uno por cada dos parcelas de alrededor. */
	String zona() {
		return this.vecinos == 0 ? "Sin vecinos" : this.activos >= 3 && this.activos * 2 >= this.cerca ? "Muy transitada" : this.activos * 5 >= this.cerca ? "Habitada" : "Tranquila";
	}

	String frase() {
		return this.vecinos == 0 ? "Aún no tiene vecinos" : "Zona " + this.zona().toLowerCase(java.util.Locale.ROOT);
	}

	String detalle() {
		return this.ocupadas == 0 ? "&fTodas las parcelas de alrededor están libres."
			: "&fAlrededor hay &e" + this.cerca + " parcelas&f, &e" + this.ocupadas + " con dueño&f. " + (this.vecinos == 0 ? "Son todas tuyas."
				: this.activos == 0 ? "Ningún vecino ha entrado esta semana." : this.activos == 1 ? "&eUn vecino &fha entrado esta semana." : "&e" + this.activos + " vecinos &fhan entrado esta semana.");
	}

	/** De la entrada de la parcela a la plaza. */
	static int plaza(Plano.Parcela p) {
		return (int) Math.sqrt(p.umbral().distSqr(Plano.SPAWN));
	}
}
