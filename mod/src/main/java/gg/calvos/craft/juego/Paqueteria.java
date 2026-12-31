package gg.calvos.craft.juego;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import gg.calvos.craft.Archivos;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Guardado;
import gg.calvos.craft.Marca;
import gg.calvos.craft.ciudad.Vecinos;
import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Paquetes entre jugadores, estén conectados o no. Cada uno tiene un buzón; quien envía ocupa unos pocos huecos de él y solo ve los suyos.
 * Cada envío lleva un número, para que quien lo hizo sepa qué dejó, a quién y si ya se ha recogido.
 */
public final class Paqueteria {
	static final String CLAVE = "paqueteria", FIGURA = "paquetes", TITULO = "Paquetería", ENVIOS = "Mis envíos", ENVIAR = "Enviar un paquete";
	/** Lo que cabe en el buzón de cada jugador, y lo que puede tener en él un mismo remitente sin que se haya recogido. */
	static final int BUZON = 24, POR_REMITENTE = 6;
	/** Lo que puede tener sin recoger entre todos los buzones, y los envíos ya recogidos que se conservan de cada remitente. */
	private static final int EN_CAMINO = 60, TERMINADOS = 40;
	static final String PERSONAL = "Los premios y las piezas de tu base no se pueden enviar.";
	/** Todo va en el mismo archivo: una caja llena de libros escritos ocuparía más que lo demás junto. */
	private static final int LETRAS_MAXIMAS = 40_000;
	/** Cuánto se recuerda un envío después de recogerse entero. */
	private static final long RECUERDO = 14 * 24 * 60 * 60_000L;
	private static final int POR_PAGINA = 6, OFRECIDOS = 6;
	private static final Gson GSON = new GsonBuilder().create();

	/** Un objeto enviado. Lo que se recoge a medias, por falta de sitio, sigue pendiente con lo que quede. */
	static final class Objeto {
		JsonElement objeto;
		/** Los que se enviaron. */
		int cuantos;
		/** Cuándo se recogió, o 0. */
		long recogido;
		private transient ItemStack visto;

		/** Vacío si es de un mod que ya no está: se conserva guardado, pero ni se enseña ni ocupa sitio. */
		ItemStack ver() {
			if (this.visto == null) {
				this.visto = ItemStack.CODEC.parse(formato(), this.objeto).result().orElse(ItemStack.EMPTY);
			}
			return this.visto;
		}

		boolean pendiente() {
			return this.recogido == 0 && !this.ver().isEmpty();
		}

		private void poner(ItemStack que) {
			this.objeto = codificar(que);
			this.visto = que.copy();
		}

		/** Ya recogido, solo hace falta para enseñarlo: se guarda sin lo que llevaba dentro. */
		private void recoger() {
			this.recogido = System.currentTimeMillis();
			ItemStack antes = this.ver(), solo = new ItemStack(antes.getItem());
			solo.copyFrom(DataComponents.CUSTOM_NAME, antes);
			solo.copyFrom(DataComponents.ITEM_NAME, antes);
			solo.copyFrom(DataComponents.ITEM_MODEL, antes);
			this.poner(solo);
		}
	}

	static final class Paquete {
		int numero;
		UUID de, para;
		long enviado;
		List<Objeto> objetos = new ArrayList<>();

		List<Objeto> pendientes() {
			return this.objetos.stream().filter(Objeto::pendiente).toList();
		}

		private long ultimo() {
			return this.objetos.stream().mapToLong(o -> o.recogido).max().orElse(0);
		}
	}

	/** Un objeto por recoger y el paquete en el que vino. */
	record Hueco(Paquete paquete, Objeto objeto) {
	}

	private static final class Datos {
		int ultimo;
		List<Paquete> paquetes = new ArrayList<>();
	}

	private static Datos datos = new Datos();
	private static Path archivo;

	private Paqueteria() {
	}

	// ---- Guardado ----

	public static void cargar(MinecraftServer s) {
		archivo = s.getWorldPath(LevelResource.ROOT).resolve(CalvosCraft.ID).resolve("paquetes.json");
		datos = new Datos();
		if (!Files.exists(archivo)) {
			return;
		}
		try (Reader r = Files.newBufferedReader(archivo)) {
			Datos leidos = GSON.fromJson(r, Datos.class);
			if (leidos == null) {
				throw new IOException("archivo vacío");
			}
			datos = leidos;
		} catch (IOException | RuntimeException e) {
			// Empezar de cero borraría lo que hay en los buzones en cuanto alguien enviara algo.
			throw new IllegalStateException("No se pueden leer los paquetes: " + archivo, e);
		}
	}

	private static void guardar() {
		long limite = System.currentTimeMillis() - RECUERDO;
		Map<UUID, Integer> terminados = new HashMap<>();
		Set<Paquete> sobran = Collections.newSetFromMap(new IdentityHashMap<>());
		for (Paquete p : datos.paquetes.reversed()) {
			if (p.objetos.stream().allMatch(o -> o.recogido > 0) && (terminados.merge(p.de, 1, Integer::sum) > TERMINADOS || p.ultimo() < limite)) {
				sobran.add(p);
			}
		}
		datos.paquetes.removeIf(sobran::contains);
		Guardado.asegurar();
		try {
			Archivos.escribir(archivo, GSON.toJson(datos));
		} catch (IOException e) {
			CalvosCraft.LOG.error("No se han podido guardar los paquetes", e);
			throw new UncheckedIOException(e);
		}
	}

	private static DynamicOps<JsonElement> formato() {
		return CalvosCraft.servidor().registryAccess().createSerializationContext(JsonOps.INSTANCE);
	}

	private static JsonElement codificar(ItemStack que) {
		return ItemStack.CODEC.encodeStart(formato(), que).getOrThrow();
	}

	// ---- Los buzones ----

	/** El dueño del buzón: quien ha unido su cuenta de Bedrock a la de Java tiene uno solo. */
	private static UUID titular(UUID id) {
		Cuentas.Java java = Cuentas.de(id);
		return java == null ? id : java.id();
	}

	/** Lo que hay por recoger en ese buzón, de lo más antiguo a lo más nuevo. */
	static List<Hueco> buzon(UUID para) {
		return datos.paquetes.stream().filter(p -> titular(p.para).equals(para)).flatMap(p -> p.pendientes().stream().map(o -> new Hueco(p, o))).toList();
	}

	/** Cuántos paquetes tiene por recoger. */
	static int porRecoger(UUID id) {
		return (int) datos.paquetes.stream().filter(p -> titular(p.para).equals(id) && !p.pendientes().isEmpty()).count();
	}

	/** Lo que ese remitente tiene en ese buzón. */
	static List<Hueco> suyos(UUID de, UUID para) {
		return buzon(para).stream().filter(h -> titular(h.paquete.de).equals(de)).toList();
	}

	static int libres(UUID para) {
		return Math.max(0, BUZON - buzon(para).size());
	}

	/** Cuántos objetos más puede dejarle. */
	static int caben(UUID de, UUID para) {
		return Math.clamp(POR_REMITENTE - suyos(de, para).size(), 0, Math.min(libres(para), quedan(de)));
	}

	/** Cuántos objetos más puede enviar hasta que se recojan otros. */
	private static int quedan(UUID de) {
		return Math.max(0, EN_CAMINO - envios(de).stream().mapToInt(p -> p.pendientes().size()).sum());
	}

	private static List<Paquete> envios(UUID de) {
		return datos.paquetes.reversed().stream().filter(p -> titular(p.de).equals(de)).toList();
	}

	private static Paquete envio(UUID de, int numero) {
		return envios(de).stream().filter(p -> p.numero == numero).findFirst().orElse(null);
	}

	static String objetos(int n) {
		return n == 1 ? "1 objeto" : n + " objetos";
	}

	/** Lo que es de cada uno no cambia de manos, tampoco dentro de una caja o de un saco. */
	static boolean personal(ItemStack i) {
		return ObjetoBase.es(i) || Recompensas.dueno(i) != null
			|| i.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItemCopyStream().anyMatch(Paqueteria::personal)
			|| i.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY).itemCopies().anyMatch(Paqueteria::personal);
	}

	/** Mientras se construye no se abre: por ahí saldría lo creado. */
	private static boolean impide(ServerPlayer j) {
		if (!Obra.activa(j)) {
			return Obra.impideVender(j);
		}
		j.sendSystemMessage(Texto.aviso("&fLos paquetes se envían y se recogen en modo supervivencia. Sal antes del modo creativo con &e/creativo&f."));
		return true;
	}

	/** Por qué no se le puede enviar nada a esa persona, o null. */
	private static String pega(ServerPlayer j, UUID para) {
		if (para.equals(j.getUUID())) {
			return "No puedes enviarte paquetes. Para guardar tus objetos, usa /baul.";
		}
		if (Nombres.ignora(para, j)) {
			return Parcelas.nombre(para) + " no acepta paquetes tuyos.";
		}
		return null;
	}

	/** Deja esos objetos en el buzón. @return por qué no se ha podido, o null */
	static String enviar(ServerPlayer j, UUID para, List<ItemStack> cosas) {
		String pega = pega(j, para);
		if (pega != null) {
			return pega;
		}
		int caben = caben(j.getUUID(), para);
		if (cosas.size() > caben) {
			return caben == 0 ? "Ya no caben más objetos." : "En su buzón ya solo " + (caben == 1 ? "cabe 1 objeto." : "caben " + caben + " objetos.");
		}
		Paquete p = new Paquete();
		for (ItemStack i : cosas) {
			if (personal(i)) {
				return PERSONAL;
			}
			Objeto o = new Objeto();
			o.poner(i);
			o.cuantos = i.getCount();
			if (o.objeto.toString().length() > LETRAS_MAXIMAS) {
				return "Una de las cajas contiene demasiados objetos. Envía su contenido por separado.";
			}
			p.objetos.add(o);
		}
		p.numero = ++datos.ultimo;
		p.de = j.getUUID();
		p.para = para;
		p.enviado = System.currentTimeMillis();
		datos.paquetes.add(p);
		try {
			guardar();
		} catch (UncheckedIOException e) {
			datos.paquetes.remove(p);
			return "No se ha podido enviar el paquete. Inténtalo de nuevo más adelante.";
		}
		avisar(p);
		return null;
	}

	/** El número del último envío. */
	static int ultimo() {
		return datos.ultimo;
	}

	private static void avisar(Paquete p) {
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(p.para);
		if (otro == null || !Sesion.iniciada(otro)) {
			// Al entrar lo leerá en el chat; en la campana puede verlo después.
			Buzon.dejar(p.para, FIGURA, Parcelas.nombre(p.de) + " te ha enviado un paquete", "Recógelo en la ciudad", "/paquetes recoger");
			return;
		}
		otro.sendSystemMessage(
			Texto.aviso("&e" + Parcelas.nombre(p.de) + " &fte ha enviado un paquete con " + objetos(p.objetos.size()) + ". ").append(Texto.boton("&a[Recogerlo]", "/paquetes recoger", "&7Abre tu buzón"))
		);
		if (libres(p.para) == 0) {
			otro.sendSystemMessage(Texto.aviso("&eTu buzón está lleno. &fRecoge objetos para poder recibir más paquetes."));
		}
		otro.level().playSound(null, otro.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
	}

	/** Al entrar: lo que espera en su buzón. */
	static void alEntrar(ServerPlayer j) {
		int n = porRecoger(j.getUUID());
		if (n == 0) {
			return;
		}
		List<String> quienes = buzon(j.getUUID()).stream().map(h -> Parcelas.nombre(h.paquete.de)).distinct().toList();
		String de = quienes.size() == 1 ? quienes.getFirst() : quienes.size() == 2 ? quienes.getFirst() + " y " + quienes.getLast() : quienes.getFirst() + " y " + (quienes.size() - 1) + " jugadores más";
		j.sendSystemMessage(
			Texto.aviso("&f" + (n == 1 ? "Tienes un paquete" : "Tienes " + n + " paquetes") + " de &e" + de + "&f. ").append(Texto.boton(n == 1 ? "&a[Recogerlo]" : "&a[Recogerlos]", "/paquetes recoger", "&7Abre tu buzón"))
		);
	}

	/** Pasa un objeto del buzón al inventario. @return si ya no queda nada de él en el buzón */
	private static boolean coger(ServerPlayer j, Hueco h) {
		ItemStack que = h.objeto.ver().copy();
		int antes = que.getCount();
		j.getInventory().add(que);
		if (que.isEmpty()) {
			h.objeto.recoger();
		} else if (que.getCount() < antes) {
			h.objeto.poner(que);
		}
		return que.isEmpty();
	}

	/** @return lo que se lee después */
	static String recoger(ServerPlayer j, List<Hueco> cuales) {
		int hechos = 0;
		List<Paquete> tocados = new ArrayList<>();
		for (Hueco h : cuales) {
			// Quien lo envió ha podido recuperarlo mientras se miraba.
			if (!h.objeto.pendiente() || !datos.paquetes.contains(h.paquete) || !h.paquete.objetos.contains(h.objeto)) {
				continue;
			}
			if (coger(j, h)) {
				hechos++;
				if (!tocados.contains(h.paquete)) {
					tocados.add(h.paquete);
				}
			}
		}
		guardar();
		Mercado.asentar(j);
		for (Paquete p : tocados) {
			ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(titular(p.de));
			if (otro != null && p.pendientes().isEmpty()) {
				otro.sendSystemMessage(Texto.aviso("&e" + j.getGameProfile().name() + " &fha recogido tu paquete " + p.numero + "."));
			}
		}
		if (hechos > 0) {
			j.level().playSound(null, j.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.1F);
		}
		boolean faltan = cuales.stream().anyMatch(h -> h.objeto.pendiente() && h.paquete.objetos.contains(h.objeto));
		return faltan ? "Tu inventario está lleno. Libera espacio para recoger el resto." : hechos == 0 ? "Ese objeto ya no está en tu buzón." : hechos == 1 ? "Objeto recogido." : "Has recogido " + hechos + " objetos.";
	}

	/** Quien lo envió se arrepiente antes de que se recoja. */
	static void recuperar(ServerPlayer j, int numero, boolean seguro) {
		Paquete p = envio(j.getUUID(), numero);
		if (impide(j) || p == null) {
			return;
		}
		if (!seguro && !p.pendientes().isEmpty()) {
			Administracion.confirmar(
				j, "¿Seguro que quieres recuperar el paquete " + numero + "?", "&fVolverá a tu inventario y &e" + Parcelas.nombre(titular(p.para)) + " &fno podrá recogerlo.",
				"No, dejarlo", "&cSí, recuperarlo", "/paquetes recuperar " + numero + " confirmar", "/paquetes ver " + numero
			);
			return;
		}
		int vuelven = 0;
		for (Objeto o : p.pendientes()) {
			if (coger(j, new Hueco(p, o))) {
				p.objetos.remove(o);
				vuelven++;
			}
		}
		if (p.objetos.isEmpty()) {
			datos.paquetes.remove(p);
		}
		guardar();
		Mercado.asentar(j);
		if (!p.pendientes().isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&cTu inventario está lleno. &fLibera espacio para recuperar el resto."));
			ver(j, numero);
			return;
		}
		j.sendSystemMessage(Texto.aviso(vuelven == 0 ? "&fEse paquete ya se ha recogido." : "&aHas recuperado " + objetos(vuelven) + " del paquete " + numero + "."));
		envios(j, 1);
	}

	/** Si se va con un paquete a medio preparar, lo que había dentro vuelve a su inventario antes de que se guarde. */
	public static void salir(ServerPlayer j) {
		if (j.containerMenu instanceof MenuEnvio m) {
			m.devolver();
		}
	}

	// ---- Las ventanas ----

	/** La portada. */
	static void abrir(ServerPlayer j) {
		int hay = buzon(j.getUUID()).size(), paquetes = porRecoger(j.getUUID());
		long fuera = envios(j.getUUID()).stream().filter(p -> !p.pendientes().isEmpty()).count();
		ActionButton recoger = Ventanas.boton("chest", paquetes == 0 ? "Mi buzón" : paquetes == 1 ? "Recoger mi paquete" : "Recoger mis " + paquetes + " paquetes", "&7Objetos que te han enviado", 220, Ventanas.orden("/paquetes recoger"));
		ActionButton enviar = Ventanas.boton("bundle", ENVIAR, "&7Envía objetos a otro jugador, aunque no esté conectado", 220, Ventanas.orden("/paquetes enviar"));
		List<ActionButton> botones = new ArrayList<>(List.of(
			Ventanas.principal(paquetes > 0 ? recoger : enviar), paquetes > 0 ? enviar : recoger,
			Ventanas.boton("writable_book", ENVIOS, "&7Contenido, destinatario y estado de cada envío", 220, Ventanas.orden("/paquetes envios"))
		));
		// Quien atiende el puesto también tiene su historia: su clic abre esta ventana, así que se empieza y se sigue desde aquí.
		String quien = Vecinos.quienAtiende(CLAVE);
		Misiones.Estado suya = quien == null ? Misiones.Estado.NADA : Misiones.estado(j, quien);
		if (suya != Misiones.Estado.NADA) {
			boolean nueva = suya == Misiones.Estado.DISPONIBLE;
			botones.add(Ventanas.boton("filled_map", nueva ? Misiones.corto(quien) + " necesita ayuda" : "Tu misión con " + Misiones.corto(quien), nueva ? "&7Consulta qué te pide" : "&7Mira cómo va", 220, Ventanas.orden("/paquetes mision")));
		}
		Ventanas.abrir(
			j, "&l" + TITULO, true, DialogAction.CLOSE,
			List.of(Ventanas.cifras(new Ventanas.Cifra("Tu buzón", hay + " de " + BUZON).con("paquetes"), new Ventanas.Cifra("Envíos sin recoger", String.valueOf(fuera)))), List.of(), botones,
			Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	static void mision(ServerPlayer j) {
		String quien = Vecinos.quienAtiende(CLAVE);
		if (quien != null && !Obra.activa(j)) {
			MenuMisiones.abrir(j, quien);
		}
	}

	static void recoger(ServerPlayer j) {
		if (!impide(j)) {
			MenuBuzon.abrir(j);
		}
	}

	/** A quién: primero, los que están conectados y aquellos a los que ya se ha enviado algo; con el nombre se llega a cualquiera. */
	static void destinatario(ServerPlayer j, String error) {
		if (impide(j)) {
			return;
		}
		List<String> conectados = Ventanas.conectados(j);
		Stream<String> conocidos = Stream.concat(envios(j.getUUID()).stream().map(p -> Parcelas.nombre(titular(p.para))), Parcelas.amigos(j.getUUID()).stream());
		List<ActionButton> botones = new ArrayList<>();
		botones.add(Ventanas.principal(Ventanas.boton(Formularios.usa(j) ? "Escribir el nombre" : "Continuar", null, 220, Ventanas.plantilla("paquetes enviar $(nombre)"))));
		Stream.concat(conectados.stream(), conocidos).distinct().filter(n -> !n.equals(j.getGameProfile().name())).limit(OFRECIDOS).forEach(n ->
			botones.add(Ventanas.deJugador(n, "&f" + n, conectados.contains(n) ? "&7Está en línea" : "&7Lo recogerá cuando entre", 220, Ventanas.orden("/paquetes enviar " + n)))
		);
		Ventanas.abrir(
			j, "&l" + ENVIAR, true, DialogAction.CLOSE, List.of(Ventanas.texto(error != null ? "&c" + error : "&f¿Para quién es?")),
			List.of(Ventanas.campo("nombre", "Nombre del jugador", 32)), botones, Ventanas.boton("Volver", null, 100, Ventanas.orden("/paquetes")), 1
		);
	}

	static void preparar(ServerPlayer j, String nombre) {
		if (impide(j)) {
			return;
		}
		UUID id = nombre.isBlank() ? null : Parcelas.buscar(nombre.strip());
		if (id == null) {
			destinatario(j, nombre.isBlank() ? "Escribe el nombre del destinatario." : "Nadie llamado «" + Escritura.limpio(nombre.strip()) + "» ha entrado en el servidor.");
			return;
		}
		UUID para = titular(id);
		String pega = pega(j, para);
		if (pega == null && caben(j.getUUID(), para) == 0) {
			pega = quedan(j.getUUID()) == 0 ? "Tienes demasiados objetos sin recoger. Espera a que los recojan o recupéralos en «" + ENVIOS + "»."
				: libres(para) == 0 ? "El buzón de " + Parcelas.nombre(para) + " está lleno. Podrás enviarle objetos cuando lo vacíe."
				: "Ya tienes " + POR_REMITENTE + " objetos en el buzón de " + Parcelas.nombre(para) + ". Podrás enviarle más cuando los recoja.";
		}
		if (pega != null) {
			destinatario(j, pega);
			return;
		}
		MenuEnvio.abrir(j, para);
	}

	private static String estado(Paquete p) {
		int faltan = p.pendientes().size(), todos = p.objetos.size();
		return faltan == 0 ? "&aRecogido " + Administradores.hace(p.ultimo()) : faltan == todos ? "&eSin recoger" : "&eRecogidos " + (todos - faltan) + " de " + todos;
	}

	static void envios(ServerPlayer j, int pagina) {
		List<Paquete> todos = envios(j.getUUID());
		int paginas = Math.max(1, Math.ceilDiv(todos.size(), POR_PAGINA)), esta = Math.clamp(pagina, 1, paginas);
		List<ActionButton> botones = new ArrayList<>();
		for (Paquete p : todos.stream().skip((esta - 1L) * POR_PAGINA).limit(POR_PAGINA).toList()) {
			String quien = Parcelas.nombre(titular(p.para));
			ActionButton b = Ventanas.deJugador(quien, "&fPaquete " + p.numero + " &7para &f" + quien + "  " + estado(p), null, 300, Ventanas.orden("/paquetes ver " + p.numero));
			botones.add(new ActionButton(new CommonButtonData(b.button().label(), Optional.of(resumen(p)), b.button().width()), b.action()));
		}
		if (todos.isEmpty()) {
			botones.add(Ventanas.principal(Ventanas.boton("bundle", ENVIAR, null, 220, Ventanas.orden("/paquetes enviar"))));
		}
		if (esta > 1) {
			botones.add(Ventanas.con(Ventanas.boton("Más recientes", null, 150, Ventanas.orden("/paquetes envios " + (esta - 1))), "anterior"));
		}
		if (esta < paginas) {
			botones.add(Ventanas.con(Ventanas.boton("Más antiguos", null, 150, Ventanas.orden("/paquetes envios " + (esta + 1))), "siguiente"));
		}
		Ventanas.abrir(
			j, Marca.poner(Texto.de("&l" + ENVIOS), paginas > 1 ? "v=1;pagina=" + esta + "/" + paginas + ";cuantos=" + todos.size() + " paquetes" : "v=1"), true, DialogAction.CLOSE,
			List.of(Ventanas.texto(todos.isEmpty() ? "&fTodavía no has enviado ningún paquete." : "&fElige un paquete para ver su contenido o recuperarlo.")), List.of(), botones,
			Ventanas.boton("Volver", null, 100, Ventanas.orden("/paquetes")), 1
		);
	}

	/** Los nombres van sin escribir: cada uno los lee en el idioma de su juego. */
	private static MutableComponent resumen(Paquete p) {
		MutableComponent t = Component.empty();
		List<Objeto> l = p.objetos.stream().filter(o -> !o.ver().isEmpty()).toList();
		for (Objeto o : l.subList(0, Math.min(3, l.size()))) {
			t.append(Texto.de("&7" + (o == l.getFirst() ? "" : ", ") + o.cuantos + " × ")).append(o.ver().getHoverName().copy().withStyle(ChatFormatting.GRAY));
		}
		return t.append(Texto.de((l.size() > 3 ? "&7 y " + (l.size() - 3) + " más" : "") + "\n&7Enviado " + Administradores.hace(p.enviado)));
	}

	/** Un envío: qué lleva y qué se ha recogido ya. */
	static void ver(ServerPlayer j, int numero) {
		Paquete p = envio(j.getUUID(), numero);
		if (p == null) {
			envios(j, 1);
			return;
		}
		List<DialogBody> cuerpo = new ArrayList<>();
		int faltan = p.pendientes().size();
		cuerpo.add(Ventanas.cifras(
			new Ventanas.Cifra("Para", Parcelas.nombre(titular(p.para)), true), new Ventanas.Cifra("Enviado", Administradores.hace(p.enviado)),
			new Ventanas.Cifra("Recogido", p.objetos.size() - faltan + " de " + p.objetos.size())
		));
		for (Objeto o : p.objetos.stream().filter(x -> !x.ver().isEmpty()).sorted(Comparator.comparing(x -> !x.pendiente())).toList()) {
			MutableComponent t = Component.empty().append(Texto.de("&f" + o.cuantos + " × ")).append(o.ver().getHoverName()).append(Texto.de(o.pendiente() ? "  &eSin recoger" : "  &aRecogido " + Administradores.hace(o.recogido)));
			cuerpo.add(new ItemBody(ItemStackTemplate.fromNonEmptyStack(o.ver()), Optional.of(new PlainMessage(t, 230)), false, true, 16, 16));
		}
		ActionButton volver = Ventanas.boton("Volver", null, 100, Ventanas.orden("/paquetes envios"));
		Ventanas.abrir(
			j, "&lPaquete " + numero, true, DialogAction.CLOSE, cuerpo, List.of(),
			faltan == 0 ? List.of(volver) : List.of(Ventanas.boton("bundle", faltan == p.objetos.size() ? "&cRecuperar el paquete" : "&cRecuperar lo que falta", "&7Vuelve a tu inventario y deja de estar en su buzón", 220, Ventanas.orden("/paquetes recuperar " + numero))),
			faltan == 0 ? null : volver, 1
		);
	}
}
