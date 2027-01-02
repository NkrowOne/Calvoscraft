package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.orden;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Campeon;
import gg.calvos.craft.ciudad.Estatua;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.AvisoPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * «Descubre la ciudad»: una misión con los lugares que merece la pena conocer. La flecha de {@link Seguimiento} lleva hasta cada uno, y al encontrarlo se cobra.
 * Para añadir uno con cada novedad basta una línea en {@link #FIJOS}: a quien ya los tenía todos se le avisa al entrar. Las estatuas se añaden solas cuando se anuncian.
 */
public final class Descubre {
	static final String TITULO = "Descubre la ciudad";
	/** Lo que paga cada lugar. Al encontrar el último se añade una tirada gratis. */
	static final int PAGA = 25;
	private static final int CADA = 10;
	/** Los avisos de los lugares, y los tics que está cada uno a la vista. */
	private static final String SERIE = "lugar:";
	private static final int A_LA_VISTA = 5 * 20;
	private static final double DESNIVEL = 14;
	/** Para los que hay que ver de cerca: la misma planta, hasta dónde puede tapar lo que los rodea (un mostrador, su propia peana) y cuánto puede desviar la vista quien no los busca. */
	private static final double PLANTA = 3, BORDE = 1.5, DE_FRENTE = Math.cos(Math.toRadians(35));
	/** El lugar que tenía delante cada uno en la comprobación anterior. Quien solo pasa corriendo no lo descubre. */
	private static final Map<UUID, String> DELANTE = new HashMap<>();

	/**
	 * @param clave con la que se guarda: no debe cambiar; @param nombre con su artículo, «la armería»; @param rotulo como título, sin el artículo: hasta 19 letras, que es lo que cabe en la tarjeta dorada
	 * @param donde en qué parte de la ciudad; @param dice qué se puede hacer allí, en una frase; @param radio a cuántos bloques se da por encontrado
	 * @param sitio dónde está para ese jugador, o null si aún no existe. Sale siempre de los datos de la ciudad: si algo se mueve, la flecha lo sigue
	 * @param cerca lo que hay que ver de cerca para darlo por encontrado: quien atiende la tienda, el cronómetro de la salida… Null si es tan grande que basta con acercarse
	 */
	private record Lugar(String clave, String nombre, String rotulo, String donde, String dice, String icono, double radio, Function<ServerPlayer, Vec3> sitio, Supplier<Vec3> cerca) {
		private Lugar(String clave, String nombre, String rotulo, String donde, String dice, String icono, double radio, Function<ServerPlayer, Vec3> sitio) {
			this(clave, nombre, rotulo, donde, dice, icono, radio, sitio, null);
		}

		/** Uno de los que hay que ver de cerca, a su altura y sin nada en medio. */
		private static Lugar visto(String clave, String nombre, String rotulo, String donde, String dice, String icono, double radio, Supplier<Vec3> cerca) {
			return new Lugar(clave, nombre, rotulo, donde, dice, icono, radio, j -> cerca.get(), cerca);
		}
	}

	private static final List<Lugar> FIJOS = List.of(
		new Lugar("calvomatica", "la Calvomática", "Calvomática", "En la plaza", "Haz clic en ella y cambia tus monedas por premios.", "calvoscraft:premio_tirada", 7, j -> enPlano("calvomatica")),
		Lugar.visto("mercado", "el Mercado", "Mercado", "En la plaza", "Compra y vende con Candela y con otros jugadores.", "emerald", 5, () -> atiende("mercado")),
		Lugar.visto("armeria", "la Armería", "Armería", "En el centro", "Armas, kits y, con Fausto, armas especiales.", "iron_sword", 5, () -> atiende("armeria")),
		Lugar.visto(MenuTaller.CLAVE, "el Taller", "Taller", "En el centro", "Acude para reparar, mejorar o grabar tu equipo.", "anvil", 5, () -> atiende(MenuTaller.CLAVE)),
		Lugar.visto(Sastreria.CLAVE, "la Sastrería", "Sastrería", "En el centro", "La abuela Pura vende mochilas en tres estilos.", "brown_bundle", 5, () -> atiende(Sastreria.CLAVE)),
		Lugar.visto(Bazar.CLAVE, "el Bazar", "Bazar", "En el centro", "Gus vende juguetes y objetos raros.", "calvoscraft:arma/lampara", 5, () -> atiende(Bazar.CLAVE)),
		Lugar.visto(Instrumentos.CLAVE, "Musicalvos", "Musicalvos", "En el centro", "Prueba y compra instrumentos con Lola.", "calvoscraft:arma/electrica", 5, () -> atiende(Instrumentos.CLAVE)),
		Lugar.visto(Comida.CLAVE, "Pizza Calva", "Pizza Calva", "En el centro", "Vito vende pizzas, platos calientes y dulces.", "calvoscraft:arma/pizza", 5, () -> atiende(Comida.CLAVE)),
		Lugar.visto("inmobiliaria", "la Inmobiliaria", "Inmobiliaria", "En la plaza", "Compra parcelas a otros jugadores o vende la tuya.", "oak_door", 5, () -> atiende("inmobiliaria")),
		Lugar.visto(Paqueteria.CLAVE, "la Paquetería", "Paquetería", "En la plaza", "Deja objetos a otros jugadores y recoge los tuyos.", "chest", 5, () -> atiende(Paqueteria.CLAVE)),
		new Lugar("podio", "el podio del torneo", "Podio", "En la plaza", "Gana el torneo del viernes y tu figura ocupará su lugar.", "gold_ingot", 4, j -> Recompensas.delTorneo() == null ? null : Campeon.donde(), Campeon::donde),
		new Lugar("noria", "la noria", "Noria", "En el Barrio Oeste", "Haz clic derecho en el andén para subir.", "lantern", 5, j -> Lugares.cerca(j, "NORIA")),
		new Lugar("poste", "el poste de viaje", "Poste", "En la plaza", "Tócalo y elige a qué parte de la ciudad quieres ir.", "end_portal_frame", 4, j -> poste("plaza"), () -> punto(dePoste("plaza"))),
		new Lugar("cerezo", "el Gran Cerezo", "Gran Cerezo", "En el Barrio Norte", "Desde su poste de viaje puedes volver a la plaza.", "cherry_sapling", 6, j -> poste("cerezo")),
		new Lugar("auditorio", "el Auditorio", "Auditorio", "En el Barrio Norte", "Junto a su poste de viaje hay parcelas para elegir.", "jukebox", 6, j -> poste("auditorio")),
		new Lugar("invernadero", "el Invernadero", "Invernadero", "En el Barrio Norte", "Junto a su poste de viaje hay parcelas para elegir.", "oak_sapling", 6, j -> poste("invernadero")),
		new Lugar("pueblo", "el Pueblo Blanco", "Pueblo Blanco", "Detrás de Calvos.gg", "Sube por sus calles hasta la iglesia y el campanario.", "bell", 9, j -> hito("pueblo")),
		new Lugar("reloj", "la Torre del Reloj", "Torre del Reloj", "En el Barrio Norte", "Marca la hora del juego. Sube hasta la campana.", "clock", 8, j -> hito("reloj")),
		new Lugar("roble", "el Gran Roble", "Gran Roble", "En el Barrio Sur", "Una escalera rodea el tronco hasta el mirador.", "oak_log", 8, j -> hito("roble")),
		new Lugar("jardin", "la Torre Jardín", "Torre Jardín", "En el Barrio Sur", "Diez pisos con plantas en todos los balcones.", "flowering_azalea", 8, j -> hito("jardin")),
		new Lugar("molino", "el molino", "Molino", "En el Barrio Sur", "Sus aspas giran en el prado, junto a los animales.", "wheat", 8, j -> hito("molino")),
		new Lugar("artes", "el Barrio de las Artes", "Barrio de las Artes", "Al sur de la ciudad", "Tiene un lago, el Casino, jardines y 78 parcelas.", "brush", 8, j -> poste("artes_o")),
		new Lugar("suerte", "el Casino", "Casino", "En el Barrio de las Artes", "La primera tirada del día en la rueda es gratis.", "calvoscraft:premio_monedas", 11, j -> new Vec3(0.5, Plano.SPAWN.getY(), 400.5)),
		Lugar.visto(Fiesta.CLAVE, "el Party Club Sahur", "Party Club Sahur", "En el centro", "Baila en La Pista, juega en las máquinas y hazte una foto.", "calvoscraft:fiesta/bola", 5, Fiesta::donde),
		new Lugar("tejados", "la salida de los tejados", "Salida de tejados", "Junto a la plaza", "Corre contra el reloj por las azoteas del centro.", "clock", 3.5, j -> Contrarreloj.salida(Contrarreloj.Trazado.TEJADOS), () -> Contrarreloj.cronometro(Contrarreloj.Trazado.TEJADOS)),
		new Lugar("rio", "la salida del río", "Salida del río", "En el lago del oeste", "Corre contra el reloj en barca, de lago a lago.", "clock", 3.5, j -> Contrarreloj.salida(Contrarreloj.Trazado.RIO), () -> Contrarreloj.cronometro(Contrarreloj.Trazado.RIO)),
		new Lugar("descartada", "el diseño descartado", "Descartada", "En el Barrio de las Artes", "Un diseño anterior de la Calvomática, expuesto en un parque.", "stonecutter", 11, j -> enPlano("descartada") == null ? null : enPlano("descartada").add(0.5, 0, -13)),
		new Lugar("laureada", "la obra de la semana", "Obra ganadora", "En una parcela", "Ganó el concurso de construcción. Participa con /concurso.", "painting", 7, j -> laureada())
	);

	private Descubre() {
	}

	private static Vec3 enPlano(String clave) {
		JsonObject o = Boceto.DATOS.getAsJsonObject(clave);
		return o == null ? null : new Vec3(o.get("x").getAsDouble(), Plano.SPAWN.getY(), o.get("z").getAsDouble());
	}

	/** Delante de esa construcción de los barrios. */
	private static Vec3 hito(String clave) {
		JsonObject todos = Boceto.DATOS.getAsJsonObject("hitos"), o = todos == null ? null : todos.getAsJsonObject(clave);
		return o == null ? null : punto(o);
	}

	private static Vec3 punto(JsonObject o) {
		return new Vec3(o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
	}

	private static JsonObject dePoste(String id) {
		if (Boceto.DATOS.has("postes")) {
			for (JsonElement e : Boceto.DATOS.getAsJsonArray("postes")) {
				if (e.getAsJsonObject().get("id").getAsString().equals(id)) {
					return e.getAsJsonObject();
				}
			}
		}
		return null;
	}

	/** La casilla libre que hay delante de ese poste de viaje. */
	private static Vec3 poste(String id) {
		JsonObject p = dePoste(id);
		return p == null ? null : new Vec3(p.getAsJsonArray("llega").get(0).getAsDouble(), p.get("y").getAsDouble(), p.getAsJsonArray("llega").get(1).getAsDouble());
	}

	private static Vec3 atiende(String puesto) {
		String quien = Vecinos.quienAtiende(puesto);
		return quien == null ? null : Lugares.quien(quien);
	}

	private static Vec3 laureada() {
		return Concurso.laureadas().stream().findFirst().map(n -> Vec3.atCenterOf(Plano.PARCELAS.get(n - 1).umbral())).orElse(null);
	}

	private static Lugar estatua(Monumento m) {
		String barrio = Character.toUpperCase(m.donde().charAt(0)) + m.donde().substring(1);
		return new Lugar(m.clave, m.el(), m.titular().length() > 13 ? m.rotulo() : m.titular(), barrio, m.terminada() ? "Se construyó entre todos los jugadores." : "Haz clic en su placa para aportar monedas y conseguir premios.", BuiltInRegistries.ITEM.getKey(m.enMano).getPath(), 11, j -> Estatua.de(m).delante());
	}

	/** Los que existen ahora mismo. */
	private static List<Lugar> todos(ServerPlayer j) {
		return Stream.concat(FIJOS.stream(), Monumento.anunciadas().stream().map(Descubre::estatua)).filter(l -> l.sitio.apply(j) != null).toList();
	}

	/** El de ese lugar, el mismo que en el minimapa, o null si no es ninguno. */
	static String dibujo(String clave) {
		return FIJOS.stream().anyMatch(l -> l.clave.equals(clave)) || Indicacion.lugar(clave).equals("estatuas") ? Indicacion.lugar(clave) : null;
	}

	private static Lugar cual(ServerPlayer j, String clave) {
		return todos(j).stream().filter(l -> l.clave.equals(clave)).findFirst().orElse(null);
	}

	static boolean conoce(ServerPlayer j, String clave) {
		return Parcelas.cuenta(j.getUUID()).lugares.contains(clave);
	}

	private static List<Lugar> faltan(ServerPlayer j) {
		return todos(j).stream().filter(l -> !conoce(j, l.clave)).toList();
	}

	/** Los que conoce y los que hay. */
	static int[] cuantos(ServerPlayer j) {
		int hay = todos(j).size();
		return new int[] {hay - faltan(j).size(), hay};
	}

	private static double lejos(ServerPlayer j, Lugar l) {
		Vec3 s = l.sitio.apply(j);
		return Math.hypot(s.x - j.getX(), s.z - j.getZ());
	}

	/** Si ha llegado. A los que hay que ver de cerca no basta con pasar por detrás o por la planta de arriba. */
	private static boolean en(ServerPlayer j, Lugar l) {
		if (l.cerca == null) {
			return lejos(j, l) < l.radio && Math.abs(l.sitio.apply(j).y - j.getY()) < DESNIVEL;
		}
		Vec3 hasta = l.cerca.get().subtract(j.position());
		double d = hasta.horizontalDistance();
		if (d >= l.radio || Math.abs(hasta.y) >= PLANTA) {
			return false;
		}
		Vec3 mira = Vec3.directionFromRotation(0, j.getYHeadRot());
		return (d < 1 || l.clave.equals(Seguimiento.lugar(j)) || mira.x * hasta.x + mira.z * hasta.z > d * DE_FRENTE) && despejado(j, l.cerca.get());
	}

	private static boolean despejado(ServerPlayer j, Vec3 sitio) {
		Vec3 ojos = j.getEyePosition(), cara = sitio.add(0, BORDE, 0);
		HitResult h = j.level().clip(new ClipContext(ojos, cara, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, j));
		return h.getType() == HitResult.Type.MISS || h.getLocation().closerThan(cara, BORDE);
	}

	// --- Para la línea de arriba ------------------------------------------------------------------------------

	/** @param llegado si ya está allí */
	record Rumbo(String nombre, Vec3 sitio, boolean llegado) {
	}

	/** Lo que se enseña mientras se busca ese lugar, o null si ha dejado de existir. */
	static Rumbo rumbo(ServerPlayer j, String clave) {
		Lugar l = cual(j, clave);
		if (l == null) {
			return null;
		}
		return new Rumbo(l.nombre, l.sitio.apply(j), en(j, l));
	}

	/** Todo lo que lleva a un sitio de la ciudad se dice igual: «Acude a la Armería», en la línea de arriba. */
	static String acude(String nombre) {
		String[] n = nombre.split(" ", 2);
		return "&fAcude " + switch (n[0]) {
			case "el" -> "al &e" + n[1];
			case "la" -> "a la &e" + n[1];
			default -> "a &e" + nombre;
		};
	}

	/** «Sigue la flecha hasta la Armería, en el centro», o que ya no se señala. @param clave la de un lugar o la del puesto de las armas especiales, que está dentro de la Armería */
	static MutableComponent camino(String clave, boolean seSenala) {
		boolean especiales = Arsenal.CLAVE.equals(clave);
		Lugar l = FIJOS.stream().filter(x -> x.clave.equals(especiales ? Armeria.CLAVE : clave)).findFirst().orElseThrow();
		String[] n = l.nombre.split(" ", 2);
		String hasta = "hasta " + (n[0].equals("el") || n[0].equals("la") ? n[0] + " &e" + n[1] : "&e" + l.nombre) + "&f";
		if (!seSenala) {
			return Texto.aviso("&fYa no se muestra el camino " + hasta + ".");
		}
		return Texto.aviso("&fSigue la flecha " + hasta + ", " + l.donde.substring(0, 1).toLowerCase() + l.donde.substring(1) + "." + (especiales ? " Allí atiende Fausto." : l.donde.contains("Barrio") ? " Con un poste de viaje llegas antes." : ""));
	}

	/** El nombre de un puesto de la ciudad, con su artículo. */
	static String nombre(String puesto) {
		return FIJOS.stream().filter(x -> x.clave.equals(Arsenal.CLAVE.equals(puesto) ? Armeria.CLAVE : puesto)).findFirst().orElseThrow().nombre;
	}

	/** Señala el más cercano de los que faltan. @return si queda alguno */
	private static boolean seguir(ServerPlayer j) {
		Lugar l = faltan(j).stream().min(Comparator.comparingDouble(x -> lejos(j, x))).orElse(null);
		if (l != null) {
			Seguimiento.lugar(j, l.clave);
		}
		return l != null;
	}

	// --- Encontrarlos ---------------------------------------------------------------------------------------

	static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			Lugar l = !Sesion.iniciada(j) || j.isSpectator() || Juegos.juega(j) || Bienvenida.ocupada(j) || !Proteccion.ciudad(j) ? null : faltan(j).stream().filter(x -> en(j, x)).findFirst().orElse(null);
			if (l == null) {
				DELANTE.remove(j.getUUID());
			} else if (l.clave.equals(DELANTE.put(j.getUUID(), l.clave))) {
				encontrar(j, l);
			}
		}
	}

	private static void encontrar(ServerPlayer j, Lugar l) {
		boolean buscaba = l.clave.equals(Seguimiento.lugar(j));
		int quedan = faltan(j).size() - 1, todos = todos(j).size();
		Parcelas.cambiar(j.getUUID(), c -> {
			c.lugares.add(l.clave);
			c.monedas += PAGA;
			Parcelas.anotar("Descubre la ciudad", PAGA);
			c.fichas += quedan == 0 ? 1 : 0;
		});
		if (Notificaciones.quiere(j, Notificaciones.Tipo.LUGARES)) {
			contar(j, l, quedan, todos);
		}
		if (buscaba && !seguir(j)) {
			Seguimiento.dejar(j);
		}
	}

	private static void contar(ServerPlayer j, Lugar l, int quedan, int todos) {
		Misiones.sonar(j, quedan == 0 ? SoundEvents.PLAYER_LEVELUP : SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, quedan == 0 ? 0.7F : 0.35F, quedan == 0 ? 1 : 1.35F);
		// Con el modpack, una tarjeta dorada, sin título en mitad de la pantalla ni líneas en el chat. Sin él, un logro de Minecraft y una línea en el chat.
		String cuantos = "Lugar descubierto · " + (todos - quedan) + " de " + todos;
		if (Peticiones.avisar(j, new AvisoPayload(SERIE + l.clave, "descubre", cuantos, l.rotulo, "+¤" + PAGA, l.dice, A_LA_VISTA))) {
			if (quedan == 0) {
				Peticiones.avisar(j, new AvisoPayload(SERIE + "todos", "calvomatica", TITULO, "Ciudad completa", "Tirada gratis", "Ya conoces todos los lugares. Úsala en la Calvomática.", A_LA_VISTA));
			}
		} else {
			Item dibujo = BuiltInRegistries.ITEM.getOptional(Identifier.parse(l.icono)).filter(i -> !l.icono.contains(":")).orElse(Items.COMPASS);
			LogroDeSerie.mostrar(j, new ItemStack(dibujo), "Lugar: " + l.rotulo);
			MutableComponent t = Texto.aviso("&aHas descubierto " + l.nombre + ": &e+¤" + PAGA + "&f. " + l.dice + " ");
			if (quedan == 0) {
				t.append(Texto.de("&a&lYa conoces toda la ciudad. &fTienes &duna tirada gratis &fen la Calvomática."));
			} else if (Seguimiento.lugar(j) == null) {
				t.append(Texto.boton("&a[Buscar otro lugar]", "/descubrir siguiente", quedan == 1 ? "&7Te queda uno" : "&7Te quedan " + quedan));
			}
			j.sendSystemMessage(t);
		}
	}

	/** Al entrar: si hay lugares que aún no sabía que existían. @return si lo ha dicho */
	static boolean avisar(ServerPlayer j) {
		if (Seguimiento.estrena(j)) {
			return false;
		}
		Set<String> sabe = Parcelas.cuenta(j.getUUID()).lugaresAvisados;
		List<Lugar> nuevos = faltan(j).stream().filter(l -> !sabe.contains(l.clave)).toList();
		if (nuevos.isEmpty()) {
			return false;
		}
		boolean primera = sabe.isEmpty();
		Parcelas.cambiar(j.getUUID(), c -> nuevos.forEach(l -> c.lugaresAvisados.add(l.clave)));
		j.sendSystemMessage((nuevos.size() == 1 && !primera
			? Texto.destacado("lugar", "&f&lLugar nuevo en la ciudad: &e" + nuevos.getFirst().nombre + "&f. ").append(Texto.boton("&a[Llévame]", "/descubrir " + nuevos.getFirst().clave, "&7Una flecha te guía hasta allí"))
			: Texto.destacado("lugar", "&f&lDescubre la ciudad: &fhay &e" + nuevos.size() + " lugares" + (primera ? "" : " nuevos") + " &fpor encontrar, con premio. ").append(Texto.boton("&a[Empezar]", "/descubrir", "&7Elige por dónde empezar"))));
		return true;
	}

	// --- La ventana -------------------------------------------------------------------------------------------

	static void abrir(ServerPlayer j) {
		List<Lugar> todos = new ArrayList<>(todos(j));
		boolean cerca = Proteccion.ciudad(j);
		// Primero los que faltan y, de cada grupo, los más cercanos.
		todos.sort(Comparator.comparing((Lugar l) -> conoce(j, l.clave)).thenComparingDouble(l -> cerca ? lejos(j, l) : 0));
		int van = (int) todos.stream().filter(l -> conoce(j, l.clave)).count();
		List<ActionButton> botones = new ArrayList<>();
		if (Seguimiento.lugar(j) != null) {
			botones.add(boton("compass", "&eDejar de buscar", "&7La flecha desaparece", 150, orden("/descubrir parar")));
		} else if (van < todos.size()) {
			botones.add(boton("compass", "&a&l" + (van == 0 ? "Empezar" : "Continuar"), "&7Una flecha te guía al más cercano", 150, orden("/descubrir siguiente")));
		}
		botones.add(boton("spyglass", "&eFuera de la ciudad", "&7Más lugares con premio", 150, orden("/descubrir mundo")));
		for (Lugar l : todos) {
			botones.add(boton(l.icono, (conoce(j, l.clave) ? "&a✔ " : "&f") + l.nombre.substring(0, 1).toUpperCase() + l.nombre.substring(1), "&7" + l.donde + (cerca ? " · " + Math.round(lejos(j, l)) + " m" : ""), 150, orden("/descubrir " + l.clave)));
		}
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE,
			List.of(
				Ventanas.texto(van == todos.size() ? "&fYa conoces todos los lugares. Haz clic en uno para seguir la flecha hasta él." : "&fEncuentra cada lugar y recibirás &e¤" + PAGA + "&f. Al completarlos, &duna tirada gratis&f."),
				Ventanas.barra(van, todos.size(), "&e" + van + " de " + todos.size() + " &flugares descubiertos")
			),
			List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	/** Lo que hacen sus botones. @param que «siguiente», «parar», «ciudad», «mundo» o la clave de un lugar */
	static void pedir(ServerPlayer j, String que) {
		if (que.equals("mundo")) {
			Explora.abrir(j);
			return;
		}
		if (que.equals("parar")) {
			Seguimiento.dejar(j);
			return;
		}
		Lugar l = cual(j, que);
		if (l == null && !que.equals("siguiente")) {
			if (!Explora.explicar(j, que)) {
				abrir(j);
			}
			return;
		}
		if (!Viajes.enCasa(j)) {
			return;
		}
		if (l != null) {
			Seguimiento.lugar(j, l.clave);
		} else if (!seguir(j)) {
			abrir(j);
		}
	}
}
