package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Lo que piden los vecinos cuando su historia ya ha terminado: dos recados al día, de dos vecinos distintos. Cada jugador tiene los suyos.
 * Uno es una entrega y otro tiene varios pasos, está en calvoscraft/recados.json y se hace como una misión (ver {@link Misiones}).
 * De cada recado se guarda una clave: la entrega, el vecino que la pide; el largo, «recado:cera».
 */
final class Recados {
	static final String TITULO = "Recados de hoy";
	/** Lo que se paga por una entrega y por uno con pasos. */
	static final int PAGA = 40, PAGA_LARGO = 60;
	/** Con lo que empieza la clave de los que tienen pasos. */
	static final String CLAVE = "recado:";
	private static final int AL_DIA = 2;
	/** Los días que tarda en volver a salir el mismo. */
	private static final int SIN_REPETIR = 10;
	/** Hasta dónde llega la voz de un vecino. */
	private static final double A_MANO = 7;

	/** @param cosa cómo se dice en una frase, con su cantidad */
	record Recado(Item item, int n, String cosa, String dice) {
	}

	private static final List<Recado> LISTA = List.of(
		new Recado(Items.BREAD, 12, "12 panes", "Vienen visitas y en casa solo queda medio limón. ¿Me traes pan?"),
		new Recado(Items.APPLE, 10, "10 manzanas", "El médico me ha mandado comer fruta. Una al día, dice. Me las quiero quitar de encima hoy."),
		new Recado(Items.STRING, 12, "12 hilos", "Se me ha descosido el pantalón por donde más se nota. Necesito hilo y discreción."),
		new Recado(Items.TORCH, 32, "32 antorchas", "Anoche me levanté a oscuras y le di los buenos días a una escoba. Tráeme antorchas."),
		new Recado(Items.LEATHER, 8, "8 cueros", "Quiero hacerme un sofá. Por ahora tengo el sitio y las ganas de sentarme."),
		new Recado(Items.SUGAR_CANE, 16, "16 cañas de azúcar", "Voy a escribir mis memorias y no tengo papel. Con unas cañas me apaño."),
		new Recado(Items.COD, 8, "8 bacalaos", "He prometido una paella y he comprado el arroz. Solo el arroz. ¿Me consigues pescado?"),
		new Recado(Items.OAK_PLANKS, 48, "48 tablones de roble", "La puerta de mi casa se atranca, chirría y ayer se me cayó encima. Necesito madera."),
		new Recado(Items.EGG, 8, "8 huevos", "Me apetece una tortilla y la gallina no colabora. Tráeme tú los huevos."),
		new Recado(Items.CLAY_BALL, 24, "24 bolas de arcilla", "Me he apuntado a un taller de cerámica. Mi primer botijo tiene dos fondos y ningún agujero."),
		new Recado(Items.BONE, 16, "16 huesos", "Los geranios están tristes. Dicen que el polvo de hueso les sube el ánimo."),
		new Recado(Items.CARROT, 20, "20 zanahorias", "Me han dicho que son buenas para la vista. A ver si así encuentro las gafas."),
		new Recado(Items.COPPER_INGOT, 12, "12 lingotes de cobre", "El grifo gotea al compás y ya me sé la canción. Hay que cambiar la tubería."),
		new Recado(Items.PUMPKIN, 6, "6 calabazas", "Quiero asustar a los niños del barrio. Yo solo, de momento, les doy pena."),
		new Recado(Items.HONEY_BOTTLE, 4, "4 frascos de miel", "Llevo una semana con la garganta fatal. Con miel se me pasa y vuelvo a cantar en la ducha."),
		new Recado(Items.WOOL.pick(DyeColor.WHITE), 12, "12 bloques de lana blanca", "El colchón y yo ya no nos entendemos. Con lana nueva quizá lo arreglemos.")
	);

	private static final Map<String, Misiones.Capitulo> LARGOS = new Gson().fromJson(Boceto.json("recados.json"), new TypeToken<LinkedHashMap<String, Misiones.Capitulo>>() { }.getType());

	private Recados() {
	}

	static Collection<Misiones.Capitulo> largos() {
		return LARGOS.values();
	}

	private static boolean largo(String clave) {
		return clave.startsWith(CLAVE);
	}

	/** El de varios pasos con esa clave, o null si ya no existe. */
	static Misiones.Cometido cometido(String clave) {
		Misiones.Capitulo c = LARGOS.get(clave.substring(CLAVE.length()));
		return c == null ? null : new Misiones.Cometido(clave, c.quien, c, 0, 1, PAGA_LARGO);
	}

	private static boolean existe(String clave) {
		return !largo(clave) || cometido(clave) != null;
	}

	/** Quién lo pide. */
	static String quien(String clave) {
		return largo(clave) ? cometido(clave).quien() : clave;
	}

	// --- Los de hoy ---------------------------------------------------------------------------------------

	/** Los de hoy, hechos o no. Se eligen una vez al día y no cambian: quien termina hoy una historia solo recibe los que le falten. */
	private static List<String> deHoy(UUID id) {
		if (Misiones.historias(id) == 0) {
			return List.of();
		}
		Parcelas.Cuenta c = Parcelas.paraApuntar(id);
		long hoy = Economia.hoy();
		if (c.diaRecadosDeHoy != hoy) {
			c.diaRecadosDeHoy = hoy;
			c.recadosDeHoy = new ArrayList<>(hechos(id));
			c.recadosDados.values().removeIf(dia -> hoy - dia > SIN_REPETIR);
		}
		c.recadosDeHoy.removeIf(r -> !existe(r));
		if (c.recadosDeHoy.size() < AL_DIA) {
			elegir(id, c, hoy);
		}
		return c.recadosDeHoy;
	}

	private static void elegir(UUID id, Parcelas.Cuenta c, long hoy) {
		// Siempre los mismos para el mismo día, aunque el servidor se pare antes de guardarlos.
		Random azar = new Random(hoy * 7919L ^ id.hashCode() * 31L);
		// Quien ya tiene otra cosa que pedirle no le pide también un recado: su clic abre lo otro.
		List<String> ocupados = new ArrayList<>(c.recadosDeHoy.stream().map(Recados::quien).toList());
		Misiones.Cometido semanal = Serie.toca(id), activo = Misiones.enMarcha(id);
		Stream.of(semanal, activo).filter(Objects::nonNull).forEach(m -> ocupados.add(m.quien()));
		if (c.recadosDeHoy.stream().noneMatch(Recados::largo)) {
			List<String> l = new ArrayList<>(LARGOS.keySet().stream().filter(k -> !c.recadosDados.containsKey(k) && Misiones.terminada(id, LARGOS.get(k).quien) && !ocupados.contains(LARGOS.get(k).quien)).toList());
			if (!l.isEmpty()) {
				String k = l.get(azar.nextInt(l.size()));
				c.recadosDados.put(k, hoy);
				c.recadosDeHoy.add(CLAVE + k);
				ocupados.add(LARGOS.get(k).quien);
			}
		}
		List<String> l = new ArrayList<>(Misiones.vecinos().stream().filter(v -> Misiones.terminada(id, v) && !Vecinos.atiende(v) && !ocupados.contains(v)).toList());
		Collections.shuffle(l, azar);
		l.stream().limit(AL_DIA - c.recadosDeHoy.size()).forEach(c.recadosDeHoy::add);
	}

	private static List<String> hechos(UUID id) {
		Parcelas.Cuenta c = Parcelas.cuenta(id);
		return c.diaRecados == Economia.hoy() ? c.recados : List.of();
	}

	/** Los que le quedan por hacer. */
	static List<String> pendientes(UUID id) {
		List<String> hechos = hechos(id);
		return deHoy(id).stream().filter(r -> !hechos.contains(r)).toList();
	}

	/** El que le pide hoy ese vecino y no ha hecho, o null. */
	private static String suyo(UUID id, String vecino) {
		return pendientes(id).stream().filter(r -> quien(r).equals(vecino)).findFirst().orElse(null);
	}

	static boolean deHoy(UUID id, String clave) {
		return deHoy(id).contains(clave);
	}

	static int paga(String clave) {
		return largo(clave) ? PAGA_LARGO : PAGA;
	}

	/** Lo apunta como hecho, a la vez que se cobra. El que se empezó otro día no cuenta entre los de hoy. */
	static void apuntar(Parcelas.Cuenta c, String clave) {
		if (c.diaRecados != Economia.hoy()) {
			c.recados.clear();
			c.diaRecados = Economia.hoy();
		}
		if (!largo(clave) || c.diaRecadosDeHoy == Economia.hoy() && c.recadosDeHoy.contains(clave)) {
			c.recados.add(clave);
		}
		c.hechos.merge("recados", 1, Integer::sum); // Para el rango de vecino: la lista de arriba se vacía cada día.
	}

	static Recado de(String vecino) {
		List<Recado> l = new ArrayList<>(LISTA);
		Collections.shuffle(l, new Random(Economia.hoy() * 104729L));
		// Los dos del mismo día son de vecinos distintos y piden cosas distintas.
		return l.get(Math.floorMod(Misiones.vecinos().indexOf(vecino), l.size()));
	}

	// --- Con el vecino delante ----------------------------------------------------------------------------

	/** Al hacer clic en un vecino sin nada más que tratar con él. @return si ha abierto su recado */
	static boolean hablar(ServerPlayer j, String vecino) {
		String suyo = suyo(j.getUUID(), vecino);
		if (suyo == null) {
			return false;
		}
		abrir(j, suyo);
		return true;
	}

	private static boolean cerca(ServerPlayer j, String vecino) {
		Vec3 p = Vecinos.donde(vecino);
		return p != null && Proteccion.ciudad(j) && p.distanceToSqr(j.position()) < A_MANO * A_MANO;
	}

	private static void abrir(ServerPlayer j, String clave) {
		String vecino = quien(clave);
		List<DialogBody> cuerpo = new ArrayList<>();
		List<ActionButton> l = new ArrayList<>();
		if (largo(clave)) {
			Misiones.Cometido m = cometido(clave), activo = Misiones.enMarcha(j.getUUID());
			cuerpo.add(Ventanas.texto("&e" + m.capitulo().titulo));
			cuerpo.add(Ventanas.texto("&f«" + m.capitulo().pide + "»"));
			if (activo == null) {
				l.add(Ventanas.principal(Ventanas.boton("emerald", "&f" + Compras.cobro("Aceptar", PAGA_LARGO), "&7Al terminar, vuelve con " + Misiones.corto(vecino), 220, Ventanas.orden("/misiones aceptar " + vecino))));
			} else {
				cuerpo.add(Ventanas.texto("&7Para aceptarlo, termina o deja antes &f" + activo.nombre() + "&7."));
				l.add(Ventanas.boton("filled_map", "&fVer " + activo.nombre(), null, 220, Ventanas.orden("/misiones")));
			}
		} else {
			Recado r = de(vecino);
			int lleva = SeCompra.tiene(j, r.item);
			cuerpo.add(Ventanas.texto("&f«" + r.dice + "»"));
			cuerpo.add(Ventanas.barra(Math.min(lleva, r.n), r.n, "&fTe pide &e" + r.cosa + "&f. Tienes " + lleva + "."));
			l.add(lleva >= r.n ? Ventanas.principal(Ventanas.boton("chest", "&f" + Compras.cobro("Entregar", PAGA), null, 220, Ventanas.orden("/misiones entregar " + vecino)))
				: Ventanas.boton("chest", "&7" + Compras.cobro("Entregar", PAGA), "&7Te faltan " + (r.n - lleva), 220, null));
		}
		if (Vecinos.atiende(vecino)) {
			l.add(Ventanas.boton("barrel", "&fVer la tienda", null, 220, Ventanas.orden("/misiones tienda " + vecino)));
		}
		Ventanas.abrir(j, "&6&lRecado de " + Misiones.corto(vecino), true, DialogAction.CLOSE, cuerpo, List.of(), l, Ventanas.boton("Ahora no", null, 120, null), 1);
	}

	/** Lo que tendría al hacer clic en quien atiende un puesto si no le pidiera un recado. */
	static void tienda(ServerPlayer j, String vecino) {
		if (Vecinos.atiende(vecino) && cerca(j, vecino)) {
			Mostrador.abrir(j, Vecinos.puestoDe(vecino));
		}
	}

	/** El de varios pasos: a partir de aquí se sigue como una misión. */
	static void aceptar(ServerPlayer j, String vecino) {
		String clave = suyo(j.getUUID(), vecino);
		if (clave == null || !largo(clave)) {
			j.sendSystemMessage(Texto.aviso("&fEse recado ya no está. Consulta los de hoy en &e/misiones recados&f."));
		} else if (lejos(j, vecino)) {
			return;
		} else if (Misiones.aceptar(j, cometido(clave))) {
			j.sendSystemMessage(Texto.aviso("&fRecado aceptado: &e" + cometido(clave).capitulo().titulo + "&f. Al terminar, vuelve con " + Misiones.corto(vecino) + "."));
		} else {
			abrir(j, clave);
		}
	}

	private static boolean lejos(ServerPlayer j, String vecino) {
		if (cerca(j, vecino)) {
			return false;
		}
		j.sendSystemMessage(Texto.aviso("&cAcércate a " + Misiones.corto(vecino) + " para tratar el recado."));
		return true;
	}

	static void entregar(ServerPlayer j, String vecino) {
		UUID id = j.getUUID();
		if (Obra.impideVender(j) || !pendientes(id).contains(vecino) || lejos(j, vecino)) {
			return;
		}
		Recado r = de(vecino);
		if (SeCompra.tiene(j, r.item) < r.n) {
			abrir(j, vecino);
			return;
		}
		SeCompra.quitar(j, r.item, r.n);
		Parcelas.cambiar(id, c -> {
			apuntar(c, vecino);
			c.monedas += PAGA;
			Parcelas.anotar("Recados", PAGA);
		});
		Semana.sumar(j, "misiones", 1);
		Mercado.asentar(j);
		Vec3 p = Vecinos.donde(vecino);
		j.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, p.x, p.y + 1.4, p.z, 16, 0.5, 0.6, 0.5, 0);
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
		int quedan = pendientes(id).size();
		j.sendSystemMessage(Texto.aviso("&fRecado entregado: &e+¤" + PAGA + "&f. " + (quedan == 0 ? "Mañana habrá otros." : "Te queda otro. ")).append(quedan == 0 ? Texto.de("") : Texto.boton("&e[Verlo]", "/misiones recados", "&7Quién lo pide y qué necesita")));
	}

	/** Los dos de hoy, y el camino hasta quien los pide. */
	static void lista(ServerPlayer j) {
		UUID id = j.getUUID();
		List<String> todos = deHoy(id), hechos = hechos(id);
		Misiones.Cometido activo = Misiones.enMarcha(id);
		List<ActionButton> l = new ArrayList<>();
		// El que empezó otro día y aún no ha terminado.
		if (activo != null && activo.recado() && !todos.contains(activo.clave())) {
			l.add(enMarcha(activo));
		}
		for (String clave : todos) {
			boolean hecho = hechos.contains(clave);
			String v = quien(clave), que = largo(clave) ? cometido(clave).capitulo().titulo : "Necesita " + de(v).cosa;
			if (activo != null && activo.clave().equals(clave)) {
				l.add(enMarcha(activo));
				continue;
			}
			l.add(Ventanas.boton(
				hecho ? "lime_dye" : largo(clave) ? "filled_map" : BuiltInRegistries.ITEM.getKey(de(v).item).getPath(), (hecho ? "&a" : "&f") + Vecinos.nombre(v),
				hecho ? "&7Completado" : "&7" + que + " · &e¤" + paga(clave) + "\n&eMostrar el camino", 220, hecho ? null : Ventanas.orden("/misiones camino " + v)
			));
		}
		if (todos.isEmpty()) {
			l.add(Ventanas.principal(Ventanas.boton("writable_book", "Ver las misiones", null, 220, Ventanas.orden("/misiones"))));
		}
		Ventanas.abrir(j, "&6&l" + TITULO, true, DialogAction.CLOSE, List.of(Ventanas.texto(
			todos.isEmpty() ? "&fCuando completes la historia de un vecino, podrá pedirte recados." : pendientes(id).isEmpty() ? "&fHas completado los recados de hoy. Mañana habrá otros." : "&fEstos son los recados de hoy. Mañana habrá otros.")),
			List.of(), l, Ventanas.boton("Volver", null, 120, Ventanas.orden("/misiones")), 1);
	}

	private static ActionButton enMarcha(Misiones.Cometido m) {
		return Ventanas.boton("filled_map", "&6" + Vecinos.nombre(m.quien()), "&7En curso: " + m.capitulo().titulo + "\n&eVer cómo va", 220, Ventanas.orden("/misiones"));
	}

	static void camino(ServerPlayer j, String vecino) {
		String clave = suyo(j.getUUID(), vecino);
		if (clave == null) {
			return;
		}
		if (cerca(j, vecino)) {
			abrir(j, clave);
			return;
		}
		String nombre = Misiones.corto(vecino);
		j.sendSystemMessage(Seguimiento.puesto(j, vecino, "&fHabla con &e" + nombre) ? Texto.aviso("&fSigue la flecha y habla con &e" + nombre + "&f.") : Texto.aviso("&fYa no se muestra el camino hasta &e" + nombre + "&f."));
	}
}
