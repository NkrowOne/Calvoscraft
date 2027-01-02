package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.abrir;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Maqueta;
import gg.calvos.craft.juego.Ventanas.Cifra;
import gg.calvos.craft.red.AsedioPayload.Que;
import gg.calvos.craft.red.PirateoClic;
import gg.calvos.craft.red.PirateoPayload;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Piratear el Centinela de una base: una de tres pruebas al azar (secuencia, pulso o reflejos), dentro de ella y con su dueño conectado y avisado.
 * Ninguna enseña de una vez lo que hay que hacer: una foto de la pantalla no sirve (petición del dueño). Quien la supera puede abrir puertas y llevarse unas pocas pilas de los cofres durante unos minutos.
 * El botín nunca sale por el cofre de verdad, sino por {@link Saqueo}, que lo cuenta.
 */
public final class Pirateo {
	static final int PRECIO = 850, LLEVA = 5, BOTIN = 5;
	private static final int ASALTO = 180 * 20;
	/** Lo que tiene para leer en qué consiste antes de empezar. */
	private static final int LEER = 15 * 20;
	/** Colores de cada ronda de la secuencia; lo que se ve cada uno, lo que tarda en salir el siguiente y la pausa del principio. */
	private static final int[] RONDAS = {4, 4, 5};
	private static final int SE_VE = 12, CADA = 17, ANTES = 16;
	/** El pulso: lo que tarda la luz en pasar de una casilla a otra en cada ronda, y las casillas que hay. */
	private static final int[] PASOS = {4, 3, 2};
	private static final int CARRIL = 9;
	/** Hasta cuántos tics se le cree a la ventana sobre dónde estaba la luz al pararla. */
	private static final int SE_CREE = 15;
	/** Los reflejos: cuántas veces hay que acertar, y lo que hay para la primera y para la última. */
	private static final int ACIERTOS = 8, AL_PRINCIPIO = 60, AL_FINAL = 36;
	/** Sin el dibujo, cada botón abre otra ventana y se tarda más. */
	private static final int SIN_DIBUJO = 10 * 20;
	private static final long DIA = 24L * 60 * 60 * 1000, TREGUA = 7 * DIA;

	private enum Color {
		ROJO("&c", "Rojo", "red_dye", "Rombo"), VERDE("&a", "Verde", "lime_dye", "Triángulo"), AZUL("&9", "Azul", "blue_dye", "Círculo"), AMARILLO("&e", "Amarillo", "yellow_dye", "Cuadrado");

		final String tinta, nombre, icono, figura;

		Color(String tinta, String nombre, String icono, String figura) {
			this.tinta = tinta;
			this.nombre = nombre;
			this.icono = icono;
			this.figura = figura;
		}

		String pinta() {
			return this.tinta + "&l■ " + this.nombre;
		}
	}

	private enum Tipo {
		SECUENCIA("Secuencia", 35, "Verás unos colores, de uno en uno.", "Memorízalos y repítelos en orden.", "Son tres rondas y no puedes fallar."),
		PULSO("Pulso", 25, "Una luz recorre las casillas.", "Párala en la verde tres veces.", "Solo puedes fallar una vez."),
		REFLEJOS("Reflejos", 25, "Pulsa el color o la figura que se pide.", "Los botones cambian cada vez.", "Solo puedes fallar una vez.");

		final String nombre;
		final int segundos;
		final String[] explica;

		Tipo(String nombre, int segundos, String... explica) {
			this.nombre = nombre;
			this.segundos = segundos;
			this.explica = explica;
		}
	}

	private static final class Prueba {
		Bases.Base base;
		/** El nombre de este asalto, para que sus avisos en Discord vayan juntos (ver Vinculos). */
		final String nombre = UUID.randomUUID().toString();
		Tipo tipo;
		/** Si ya ha leído lo que tiene que hacer. */
		boolean empezada;
		int hasta, ronda, van, fallos;
		/** Desde cuándo corre lo que se ve: la secuencia, la luz o los botones de los reflejos. */
		int desde;
		/** Secuencia: si se está enseñando, y el color que se ve ahora, o -1. */
		boolean mira;
		int seVe = -1;
		final List<Color> serie = new ArrayList<>();
		/** Pulso: la casilla en la que hay que parar la luz, lo que tarda en cambiar de casilla y si estaba agachado. */
		int zona, paso;
		boolean agachado;
		/** Reflejos: el color y la figura de cada botón, y qué se pide. */
		final List<Color> colores = new ArrayList<>(List.of(Color.values())), figuras = new ArrayList<>(List.of(Color.values()));
		Color pide;
		boolean pideFigura;
		/** En Bedrock y con el modpack: si tiene delante la prueba. Y lo que se le dice en el siguiente formulario. */
		boolean abierta;
		String aviso = "";
		/** El aparato, en el suelo junto al Centinela, o null si no cabía. */
		Maqueta aparato;
	}

	private static final class Asalto {
		UUID pirata;
		String nombre;
		int hasta, quedan = BOTIN;
		/** Sigue en el suelo hasta que termina el asalto. */
		Maqueta aparato;
		/** Lo que se ha llevado: sus nombres, para contárselo al dueño, y cómo se ve. */
		final List<Component> botin = new ArrayList<>();
		final List<ItemStack> pilas = new ArrayList<>();
	}

	private static final Map<UUID, Prueba> PRUEBAS = new HashMap<>();
	private static final Map<Bases.Base, Asalto> ASALTOS = new HashMap<>();

	private Pirateo() {
	}

	/** La ventana del modpack (cliente/PirateoPropio.java). */
	public static void registrar() {
		PayloadTypeRegistry.clientboundPlay().register(PirateoPayload.TYPE, PirateoPayload.STREAM_CODEC);
		PayloadTypeRegistry.serverboundPlay().register(PirateoClic.TYPE, PirateoClic.STREAM_CODEC);
		ServerPlayNetworking.registerGlobalReceiver(PirateoClic.TYPE, (c, ctx) -> ctx.server().execute(() -> {
			Prueba p = PRUEBAS.get(ctx.player().getUUID());
			if (p == null) {
				return;
			}
			switch (c.que()) {
				case PirateoClic.CIERRA -> p.abierta = false;
				case PirateoClic.EMPIEZA -> listo(ctx.player());
				case PirateoClic.PULSA -> {
					if (c.cual() >= 0 && c.cual() < Color.values().length) {
						pulsar(ctx.player(), c.cual() + 1);
					}
				}
				case PirateoClic.PARA -> parar(ctx.player(), c.cual());
				default -> {
				}
			}
		}));
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	public static boolean probando(ServerPlayer j) {
		return PRUEBAS.containsKey(j.getUUID());
	}

	static boolean abierta(Bases.Base b) {
		return ASALTOS.containsKey(b);
	}

	/** Las bases que están pirateando ahora, para avisar a su dueño. */
	static void alarmas(Map<Bases.Base, Asedio.Estado> todas) {
		ASALTOS.forEach((b, a) -> todas.put(b, new Asedio.Estado(b, Que.ABIERTA, Parcelas.nombre(a.pirata), a.hasta, ASALTO, a.botin.size())));
		PRUEBAS.forEach((id, p) -> todas.putIfAbsent(p.base, new Asedio.Estado(p.base, Que.PIRATEO, Parcelas.nombre(id), p.hasta, p.empezada ? p.tipo.segundos * 20 : LEER, 0)));
	}

	/** Mientras la están pirateando, su dueño no puede quitarla de en medio. */
	static boolean ocupada(ServerPlayer j, Bases.Base b) {
		if (!abierta(b) && PRUEBAS.values().stream().noneMatch(p -> p.base == b)) {
			return false;
		}
		j.sendSystemMessage(Texto.aviso("&cEstán pirateando este Centinela. &fEspera a que termine el asalto"));
		return true;
	}

	private static Asalto suyo(Bases.Base b, UUID quien) {
		Asalto a = ASALTOS.get(b);
		return a != null && a.pirata.equals(quien) ? a : null;
	}

	/** Lo que impide empezar, o null. */
	private static String pega(ServerPlayer j, Bases.Base b) {
		long hoy = System.currentTimeMillis();
		if (ASALTOS.containsKey(b) || PRUEBAS.values().stream().anyMatch(p -> p.base == b)) {
			return "Otro jugador ya está pirateando este Centinela.";
		}
		if (CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno) == null) {
			return "Solo puedes piratear una base cuando su dueño está conectado.";
		}
		if (hoy - Bases.de(b.dueno).desde < TREGUA) {
			return "Esta base es demasiado reciente. Vuelve dentro de unos días.";
		}
		if (hoy - b.asaltada < DIA || hoy - b.intentos.getOrDefault(j.getUUID(), 0L) < DIA) {
			return "Esta base no se puede piratear otra vez hasta que pase un día.";
		}
		return null;
	}

	/** Al escribir /base o tocar el atril en la de otro. */
	static void menu(ServerPlayer j, Bases.Base b) {
		Asalto a = suyo(b, j.getUUID());
		if (a != null) {
			j.sendSystemMessage(Texto.aviso("&aLa base está abierta. &fAbre sus cofres: puedes conseguir &e" + a.quedan + (a.quedan == 1 ? " pila más" : " pilas más")));
			return;
		}
		if (seguir(j)) {
			return;
		}
		int lleva = Bases.de(j.getUUID()).piratas;
		String pega = pega(j, b);
		List<ActionButton> botones = new ArrayList<>();
		if (pega == null && lleva > 0) {
			botones.add(principal(boton("calvoscraft:base/icono_pirata", "&c&lPiratear el Centinela", "&7Gastas un aparato y su dueño recibe un aviso", 220, orden("/base piratear"))));
		}
		abrir(
			j, "&lBase de " + Parcelas.nombre(b.dueno), true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Aparatos pirata", String.valueOf(lleva))), texto(
				pega != null ? "&f" + pega
					: lleva == 0 ? "&fPara piratear su Centinela necesitas un aparato pirata. Cuesta &e¤" + PRECIO + " &fen la Armería, en el centro de la ciudad."
					: "&fTe tocará una prueba de secuencia, pulso o reflejos. Si la superas, tendrás 3 minutos para conseguir hasta " + BOTIN + " pilas de sus cofres."
			)),
			List.of(), botones, boton("Cerrar", null, 100, null), 1
		);
	}

	static void empezar(ServerPlayer j) {
		Bases.Base b = Bases.en(j);
		if (b == null || Bases.permite(b, j) || seguir(j)) {
			return;
		}
		if (!Sesion.iniciada(j) || j.isCreative() || j.isSpectator() || pega(j, b) != null || Bases.de(j.getUUID()).piratas < 1) {
			menu(j, b);
			return;
		}
		Bases.gastarPirata(j.getUUID(), b);
		Prueba p = new Prueba();
		p.base = b;
		p.tipo = Tipo.values()[j.getRandom().nextInt(Tipo.values().length)];
		p.hasta = ahora() + leer(j);
		PRUEBAS.put(j.getUUID(), p);
		p.aparato = PiezaBase.aparato(j.level(), b);
		Asedio.empieza(b, Que.PIRATEO, j);
		Vinculos.pirateo(b.dueno, j.getUUID(), p.nombre, "empieza");
		ver(j, p);
	}

	/** En Bedrock hay algo más que leer: se dicen también los tiempos. */
	private static int leer(ServerPlayer j) {
		return LEER + (Formularios.usa(j) ? SIN_DIBUJO : 0);
	}

	private static void ronda(ServerPlayer j, Prueba p) {
		var azar = j.getRandom();
		p.desde = ahora() + ANTES;
		switch (p.tipo) {
			case SECUENCIA -> {
				p.serie.clear();
				p.van = 0;
				p.mira = true;
				p.seVe = -1;
				for (int i = 0; i < RONDAS[p.ronda]; i++) {
					// Nunca el mismo dos veces seguidas: no se distinguiría de uno solo.
					int salto = i == 0 ? azar.nextInt(4) : p.serie.getLast().ordinal() + 1 + azar.nextInt(3);
					p.serie.add(Color.values()[salto % 4]);
				}
				if (!conDibujo(j)) {
					quitar(j); // Los colores salen en medio de la pantalla.
				}
			}
			case PULSO -> {
				int antes = p.zona;
				p.paso = PASOS[p.ronda] + (conDibujo(j) ? 0 : 1); // Agacharse cuesta más que pulsar.
				p.seVe = -1;
				while (p.zona == antes) {
					p.zona = 2 + azar.nextInt(CARRIL - 4);
				}
				if (!conDibujo(j)) {
					quitar(j);
				}
			}
			case REFLEJOS -> {
				p.desde = ahora();
				Collections.shuffle(p.colores, new Random(azar.nextLong()));
				Collections.shuffle(p.figuras, new Random(azar.nextLong()));
				Color antes = p.pide;
				while (p.pide == antes) {
					p.pide = Color.values()[azar.nextInt(4)];
				}
				p.pideFigura = azar.nextBoolean();
			}
		}
		ver(j, p);
	}

	private static String quedan(Prueba p) {
		return Math.max(0, (p.hasta - ahora() + 19) / 20) + " s";
	}

	private static boolean conDibujo(ServerPlayer j) {
		return !Formularios.usa(j) && PaqueteRecursos.tiene(j);
	}

	/** Con el modpack al día, la prueba tiene su propia ventana. */
	private static boolean conVentana(ServerPlayer j) {
		return conDibujo(j) && ServerPlayNetworking.canSend(j, PirateoPayload.TYPE);
	}

	private static void enviar(ServerPlayer j, Prueba p, int que) {
		boolean repite = p.tipo == Tipo.SECUENCIA && !p.mira, reflejos = p.tipo == Tipo.REFLEJOS;
		int fase = !p.empezada ? PirateoPayload.LEE : reflejos ? PirateoPayload.REFLEJOS : p.tipo == Tipo.PULSO ? PirateoPayload.PULSO : p.mira ? PirateoPayload.MIRA : PirateoPayload.REPITE;
		List<Color> colores = !p.empezada ? List.of() : reflejos ? p.colores : repite ? p.serie.subList(0, p.van) : p.mira && p.seVe >= 0 ? List.of(p.serie.get(p.seVe)) : List.of();
		ServerPlayNetworking.send(j, new PirateoPayload(
			que, fase, p.tipo.nombre, List.of(p.tipo.explica), Math.max(0, p.hasta - ahora()), p.empezada ? p.tipo.segundos * 20 : LEER,
			p.ronda, p.tipo == Tipo.SECUENCIA ? RONDAS.length : p.tipo == Tipo.PULSO ? PASOS.length : 0,
			p.mira ? p.seVe : p.van, reflejos ? ACIERTOS : p.serie.size(), p.tipo != Tipo.SECUENCIA && p.fallos == 0,
			ahora() - p.desde, reflejos ? limite(p) : p.paso, p.zona, CARRIL, reflejos && p.pide != null ? pide(p) : "",
			colores.stream().map(Color::ordinal).toList(), reflejos && p.empezada ? p.figuras.stream().map(Color::ordinal).toList() : List.of(), ahora()
		));
	}

	/** Cómo ha terminado, en la ventana que tenga abierta. @param que con «&f» delante de lo segundo que se lee */
	private static void terminar(ServerPlayer j, Prueba p, int como, String que) {
		if (p.abierta && conVentana(j)) {
			int corte = que.indexOf("&f");
			ServerPlayNetworking.send(j, new PirateoPayload(
				como, PirateoPayload.LEE, que.substring(2, corte).strip().replaceAll("\\.$", ""), List.of(que.substring(corte + 2)), 0, 1, 0, 0, 0, 0, false, 0, 1, 0, CARRIL, "", List.of(), List.of(), ahora()
			));
		}
	}

	/** En qué casilla del carril estaba la luz en ese momento: va y vuelve. */
	private static int luz(Prueba p, int cuando) {
		int n = Math.max(0, cuando - p.desde) / p.paso % (2 * CARRIL - 2);
		return n < CARRIL ? n : 2 * CARRIL - 2 - n;
	}

	/** Cuánto hace que el servidor mandó lo que ese jugador está viendo, en tics. */
	private static int retraso(ServerPlayer j) {
		// Con Geyser, ese dato no cuenta lo que hay hasta el móvil.
		return Math.clamp((j.connection.latency() + 25) / 50, Formularios.usa(j) ? 2 : 0, 8);
	}

	private static int limite(Prueba p) {
		return AL_PRINCIPIO - (AL_PRINCIPIO - AL_FINAL) * p.van / (ACIERTOS - 1);
	}

	/** Lo que hay para cada botón cuando es otra ventana o un formulario. */
	private static int limiteSinDibujo(Prueba p) {
		return limite(p) + SIN_DIBUJO / 4;
	}

	private static String segundos(int tics) {
		int n = Math.max(1, tics / 20);
		return n == 1 ? "1 segundo" : n + " segundos";
	}

	/** Enseña la prueba como está ahora: con los gráficos del servidor, el aparato dibujado; sin ellos, ventanas y letras en medio de la pantalla. */
	private static void ver(ServerPlayer j, Prueba p) {
		if (conVentana(j)) {
			enviar(j, p, p.abierta ? PirateoPayload.SIGUE : PirateoPayload.ABRE);
			p.abierta = true;
			return;
		}
		if (conDibujo(j)) {
			if (j.containerMenu instanceof Aparato a && a.prueba == p) {
				a.contestar("");
			} else {
				Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Aparato(id, inventario, j, p), Aparato.dibujo(p)));
			}
			return;
		}
		if (Formularios.usa(j)) {
			enLista(j, p);
			return;
		}
		if (!p.empezada) {
			String[] que = p.tipo.explica.clone();
			if (p.tipo == Tipo.PULSO) {
				que[1] = "Agáchate cuando pase por la verde, tres veces.";
			}
			ventana(j, p, "&e&l" + p.tipo.nombre + "\n\n&f" + String.join("\n", que), List.of(principal(boton("ender_eye", "&a&lEmpezar", null, 220, orden("/base repetir")))), 1);
		} else if (p.tipo == Tipo.SECUENCIA && !p.mira) {
			List<ActionButton> botones = new ArrayList<>();
			for (Color c : Color.values()) {
				botones.add(boton(c.icono, c.pinta(), null, 110, orden("/base color " + (c.ordinal() + 1))));
			}
			ventana(j, p, "&fRepite la secuencia: &e" + p.van + " de " + p.serie.size(), botones, 2);
		} else if (p.tipo == Tipo.REFLEJOS) {
			List<ActionButton> botones = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				Color c = p.colores.get(i);
				botones.add(boton(c.icono, c.tinta + "&l" + p.figuras.get(i).figura + " " + c.nombre.toLowerCase(), null, 110, orden("/base color " + (i + 1))));
			}
			ventana(j, p, "&f" + pide(p) + "\n&7" + p.van + " de " + ACIERTOS + (p.fallos > 0 ? " · Ya no puedes fallar" : ""), botones, 2);
		}
	}

	/**
	 * La prueba en Bedrock. Un formulario no tiene reloj: se dice antes cuánto hay para todo y para cada botón.
	 * Cerrarlo es como cerrar el menú en Java: la prueba sigue, y en los reflejos cuenta como un fallo si pasa el tiempo de ese botón.
	 */
	private static void enLista(ServerPlayer j, Prueba p) {
		List<Formularios.Boton> botones = new ArrayList<>();
		String que;
		if (!p.empezada) {
			String[] explica = p.tipo.explica.clone();
			explica[p.tipo == Tipo.REFLEJOS ? 0 : 1] = switch (p.tipo) {
				case PULSO -> "Agáchate cuando pase por la verde, tres veces.";
				case REFLEJOS -> "Toca el color o la figura que se pide, " + ACIERTOS + " veces.";
				case SECUENCIA -> explica[1];
			};
			que = "§eTe toca la prueba de " + p.tipo.nombre.toLowerCase() + "\n\n§f" + String.join("\n", explica) + "\n\nTienes " + segundos(p.tipo.segundos * 20 + SIN_DIBUJO) + " en total."
				+ (p.tipo == Tipo.REFLEJOS ? " Para cada botón, " + segundos(limiteSinDibujo(p)) + " al principio y " + segundos(AL_FINAL + SIN_DIBUJO / 4) + " al final: si tardas más, cuenta como un fallo." : "")
				+ "\n\n§7El tiempo no se detiene al salir de este menú. Empieza antes de " + segundos(p.hasta - ahora()) + ".";
			botones.add(new Formularios.Boton("§aEmpezar", Formularios.imagen("ender_eye"), () -> listo(j)));
		} else if (p.tipo == Tipo.SECUENCIA && !p.mira) {
			que = "§fRepite la secuencia: §e" + p.van + " de " + p.serie.size() + "\n§7Ronda " + (p.ronda + 1) + " de " + RONDAS.length + "\n§7Quedan " + segundos(p.hasta - ahora()) + ".";
			for (Color c : Color.values()) {
				botones.add(new Formularios.Boton("§f" + c.nombre, Formularios.imagen(c.icono), () -> pulsar(j, c.ordinal() + 1)));
			}
		} else if (p.tipo == Tipo.REFLEJOS) {
			que = (p.aviso.isEmpty() ? "" : "§c" + p.aviso + "\n\n") + "§eToca el " + (p.pideFigura ? p.pide.figura : p.pide.nombre).toLowerCase() + "\n\n§fAciertos: " + p.van + " de " + ACIERTOS
				+ "\n§7Tienes " + segundos(p.desde + limiteSinDibujo(p) - ahora()) + " para este botón. Quedan " + segundos(p.hasta - ahora()) + " en total.";
			for (int i = 0; i < 4; i++) {
				int cual = i + 1;
				Color c = p.colores.get(i);
				botones.add(new Formularios.Boton("§f" + p.figuras.get(i).figura + " " + c.nombre.toLowerCase(), Formularios.imagen(c.icono), () -> pulsar(j, cual)));
			}
		} else {
			return; // El pulso y los colores que hay que memorizar salen en medio de la pantalla.
		}
		p.aviso = "";
		p.abierta = true;
		Formularios.lista(j, Texto.de("Piratear"), que + "\n", botones.stream().map(b -> new Formularios.Boton(b.texto(), b.imagen(), () -> {
			p.abierta = false;
			if (PRUEBAS.get(j.getUUID()) == p) {
				b.accion().run();
			} else {
				j.sendSystemMessage(Texto.de("&fLa prueba ya ha terminado."), true);
			}
		})).toList(), () -> true, () -> p.abierta = false);
	}

	/** Con el formulario cerrado, los segundos que quedan y cómo volver. */
	private static void sigue(ServerPlayer j, Prueba p) {
		if (p.abierta || !Formularios.usa(j) && !conVentana(j)) {
			return;
		}
		if (!Formularios.usa(j) || !p.empezada || p.tipo != Tipo.PULSO && !p.mira) {
			j.sendSystemMessage(Texto.de("&fLa prueba sigue: &e" + quedan(p) + "&f. " + (Formularios.usa(j) ? "Toca" : "Haz clic en") + " el Centinela para volver"), true);
		}
	}

	private static void ventana(ServerPlayer j, Prueba p, String que, List<ActionButton> botones, int columnas) {
		abrir(
			j, "&lPiratear", true, DialogAction.NONE,
			List.of(cifras(p.tipo == Tipo.SECUENCIA && p.empezada ? new Cifra("Ronda", (p.ronda + 1) + " de " + RONDAS.length) : new Cifra("Prueba", p.tipo.nombre), new Cifra("Tiempo", quedan(p))), texto(que)),
			List.of(), botones, boton("Cerrar", null, 100, null), columnas
		);
	}

	private static String pide(Prueba p) {
		return "Pulsa el " + (p.pideFigura ? p.pide.figura : p.pide.nombre).toLowerCase();
	}

	/** Vuelve a abrir la prueba que tenga a medias, sin enseñar otra vez lo que ya ha pasado. @return si la tenía */
	private static boolean seguir(ServerPlayer j) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null) {
			return false;
		}
		ver(j, p);
		return true;
	}

	/** Ya ha leído lo que tiene que hacer. */
	static void listo(ServerPlayer j) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null || p.empezada) {
			seguir(j);
			return;
		}
		p.empezada = true;
		p.hasta = ahora() + p.tipo.segundos * 20 + (conDibujo(j) ? 0 : SIN_DIBUJO);
		ronda(j, p);
	}

	static void pulsar(ServerPlayer j, int cual) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null || !p.empezada) {
			return;
		}
		if (p.tipo == Tipo.SECUENCIA && !p.mira) {
			if (p.serie.get(p.van) != Color.values()[cual - 1]) {
				fallar(j, "&cColor equivocado. &fHas perdido el aparato y esta base sigue protegida");
				return;
			}
			sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F + 0.15F * p.van);
			if (++p.van < p.serie.size()) {
				ver(j, p);
			} else {
				superada(j, p, RONDAS.length);
			}
		} else if (p.tipo == Tipo.REFLEJOS) {
			int lleva = ahora() - p.desde;
			if (conDibujo(j) && lleva < retraso(j) + 3) {
				return; // Ese clic era para los botones de antes.
			}
			boolean tarde = !conDibujo(j) && lleva > limiteSinDibujo(p);
			if (tarde || (p.pideFigura ? p.figuras : p.colores).get(cual - 1) != p.pide) {
				p.aviso = (tarde ? "Has tardado demasiado." : "Ese no era.") + " Ya no puedes fallar más.";
				tropezar(j, p);
				return;
			}
			sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F + 0.12F * p.van);
			if (++p.van < ACIERTOS) {
				ronda(j, p);
			} else {
				abierta(j, p);
			}
		}
	}

	private static void parar(ServerPlayer j) {
		parar(j, -1);
	}

	/**
	 * Para la luz donde la estaba viendo, no donde va ya en el servidor.
	 * @param lleva los tics que llevaba corriendo en su pantalla, o -1 si no lo ha dicho. Se le cree si no se aleja de lo que se calcula aquí: con un ordenador lento, lo que ve va más retrasado que su conexión
	 */
	private static void parar(ServerPlayer j, int lleva) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null || !p.empezada || p.tipo != Tipo.PULSO) {
			return;
		}
		int visto = ahora() - retraso(j);
		if (lleva >= 0 && Math.abs(p.desde + lleva - visto) <= SE_CREE) {
			visto = p.desde + lleva;
		}
		if (visto < p.desde) {
			return;
		}
		int margen = Formularios.usa(j) ? 2 : 1;
		if (IntStream.rangeClosed(visto - margen, visto + margen).noneMatch(t -> luz(p, t) == p.zona)) {
			tropezar(j, p);
			return;
		}
		sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.9F + 0.3F * p.ronda);
		superada(j, p, PASOS.length);
	}

	private static void superada(ServerPlayer j, Prueba p, int rondas) {
		if (++p.ronda < rondas) {
			ronda(j, p);
		} else {
			abierta(j, p);
		}
	}

	/** En el pulso y en los reflejos se perdona un fallo. */
	private static void tropezar(ServerPlayer j, Prueba p) {
		if (p.fallos++ > 0) {
			fallar(j, "&cHas fallado dos veces. &fHas perdido el aparato y esta base sigue protegida");
			return;
		}
		sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8F);
		ronda(j, p);
	}

	private static void abierta(ServerPlayer j, Prueba p) {
		PRUEBAS.remove(j.getUUID());
		terminar(j, p, PirateoPayload.SUPERADA, "&aCentinela pirateado &fTienes 3 minutos para abrir sus cofres y conseguir hasta " + BOTIN + " pilas.");
		cerrar(j);
		Asalto a = new Asalto();
		a.pirata = j.getUUID();
		a.nombre = p.nombre;
		a.hasta = ahora() + ASALTO;
		a.aparato = p.aparato;
		ASALTOS.put(p.base, a);
		PiezaBase.repasar(j.level(), p.base);
		sonar(j, SoundEvents.PLAYER_LEVELUP, 1);
		j.sendSystemMessage(Texto.aviso("&aCentinela pirateado. &fTienes 3 minutos para abrir sus cofres y conseguir hasta &e" + BOTIN + " pilas"));
		Asedio.empieza(p.base, Que.ABIERTA, j);
		Vinculos.abierta(p.base.dueno, a.pirata, a.nombre, ASALTO / 20);
	}

	/** Lo que cambia solo, en cada tic: el color que se enseña, la luz y los botones que nadie ha pulsado. */
	private static void correr(ServerPlayer j, Prueba p, int t) {
		boolean dibujo = conDibujo(j);
		Aparato a = j.containerMenu instanceof Aparato x && x.prueba == p ? x : null;
		switch (p.tipo) {
			case SECUENCIA -> {
				if (!p.mira) {
					return;
				}
				int van = t - p.desde, n = Math.floorDiv(van, CADA);
				if (n >= p.serie.size()) {
					p.mira = false;
					p.seVe = -1;
					ver(j, p);
					return;
				}
				int ahora = n >= 0 && van % CADA < SE_VE ? n : -1;
				if (ahora == p.seVe) {
					return;
				}
				p.seVe = ahora;
				if (ahora >= 0) {
					sonar(j, SoundEvents.NOTE_BLOCK_HAT.value(), 1.2F);
				}
				if (a != null) {
					a.contestar("");
				} else if (p.abierta && conVentana(j)) {
					enviar(j, p, PirateoPayload.SIGUE);
				} else if (!dibujo) {
					Juegos.titulo(j, ahora < 0 ? " " : p.serie.get(ahora).pinta(), "&7Ronda " + (p.ronda + 1) + " de " + RONDAS.length, 0, SE_VE + 4, 0);
				}
			}
			case PULSO -> {
				if (a != null) {
					a.mover(luz(p, t));
				} else if (!dibujo) {
					int luz = luz(p, t);
					if (luz != p.seVe) {
						p.seVe = luz;
						StringBuilder carril = new StringBuilder();
						for (int i = 0; i < CARRIL; i++) {
							carril.append(i == luz ? i == p.zona ? "&f■" : "&e■" : i == p.zona ? "&a■" : "&8■");
						}
						String debajo = "&fAgáchate en la verde &7· &e" + p.ronda + " de " + PASOS.length + " &7· &f" + quedan(p);
						Juegos.titulo(j, carril.toString(), Bedrock.es(j) ? Bedrock.tactil(debajo) : debajo, 0, 40, 0);
					}
					boolean agachado = j.isShiftKeyDown();
					if (agachado && !p.agachado) {
						parar(j);
					}
					p.agachado = agachado;
				}
			}
			case REFLEJOS -> {
				if (dibujo ? t - p.desde > limite(p) + retraso(j) + 2 : Formularios.usa(j) && !p.abierta && t - p.desde > limiteSinDibujo(p)) {
					p.aviso = "Has tardado demasiado. Ya no puedes fallar más.";
					tropezar(j, p);
				}
			}
		}
	}

	private static void fallar(ServerPlayer j, String porque) {
		Prueba p = PRUEBAS.remove(j.getUUID());
		if (p != null) {
			terminar(j, p, PirateoPayload.FALLADA, porque + ".");
		}
		cerrar(j);
		sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F);
		j.sendSystemMessage(Texto.aviso(porque));
		if (p != null) {
			recoger(p.aparato);
			avisar(p.base, "&aTu base sigue protegida: &e" + j.getGameProfile().name() + " &fno ha conseguido piratearla");
			Vinculos.pirateo(p.base.dueno, j.getUUID(), p.nombre, "falla");
		}
	}

	private static void recoger(Maqueta aparato) {
		if (aparato != null) {
			aparato.quitar();
		}
	}

	private static void cerrar(ServerPlayer j) {
		if (j.containerMenu instanceof Aparato) {
			j.closeContainer();
		} else {
			quitar(j);
			j.connection.send(new ClientboundClearTitlesPacket(true));
		}
	}

	/** Un formulario de Bedrock se cierra solo al pulsar. */
	private static void quitar(ServerPlayer j) {
		if (!Formularios.usa(j)) {
			j.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
		}
	}

	private static void sonar(ServerPlayer j, SoundEvent cual, float tono) {
		j.connection.send(new ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(cual), SoundSource.MASTER, j.getX(), j.getY(), j.getZ(), 1, tono, 0));
	}

	private static void avisar(Bases.Base b, String texto) {
		ServerPlayer dueno = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
		if (dueno != null) {
			dueno.sendSystemMessage(Texto.aviso(texto));
		}
	}

	static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		for (UUID id : List.copyOf(PRUEBAS.keySet())) {
			Prueba p = PRUEBAS.get(id);
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			if (j == null) {
				PRUEBAS.remove(id);
				recoger(p.aparato);
				Vinculos.pirateo(p.base.dueno, id, p.nombre, "falla");
			} else if (!j.isAlive() || !p.base.dentro(j.getBlockX(), j.getBlockZ()) || Bases.en(j) != p.base) {
				fallar(j, "&cHas salido de la base. &fHas perdido el aparato");
			} else if (t > p.hasta) {
				fallar(j, "&cSe ha acabado el tiempo. &fHas perdido el aparato");
			} else {
				if (p.empezada) {
					correr(j, p, t);
				}
				if ((p.hasta - t) % 20 == 0 && PRUEBAS.get(id) == p) {
					// El reloj.
					if (j.containerMenu instanceof Aparato a) {
						a.contestar("");
					} else if (p.abierta && conVentana(j)) {
						enviar(j, p, PirateoPayload.SIGUE);
					}
					sigue(j, p);
				}
			}
		}
		if (t % 10 != 0) {
			return;
		}
		PRUEBAS.values().forEach(p -> PiezaBase.chispas(s.overworld(), p.base));
		for (Iterator<Map.Entry<Bases.Base, Asalto>> it = ASALTOS.entrySet().iterator(); it.hasNext();) {
			var e = it.next();
			Asalto a = e.getValue();
			PiezaBase.humo(s.overworld(), e.getKey());
			ServerPlayer j = s.getPlayerList().getPlayer(a.pirata);
			if (j != null && j.isAlive() && t <= a.hasta && a.quedan > 0) {
				if (t % 40 == 0) {
					j.sendSystemMessage(Texto.de("&fBase abierta &e" + (a.hasta - t) / 20 + " s &7· &fPuedes conseguir &e" + a.quedan + (a.quedan == 1 ? " pila" : " pilas")), true);
				}
				continue;
			}
			it.remove();
			recoger(a.aparato);
			PiezaBase.repasar(s.overworld(), e.getKey());
			if (j != null) {
				j.sendSystemMessage(Texto.aviso("&fEl asalto ha terminado. Sal de la base: las torretas vuelven a funcionar"));
			}
			contar(e.getKey(), a);
		}
	}

	/** Lo que se ha llevado, para el dueño: ahora, o cuando vuelva si se ha ido. */
	private static void contar(Bases.Base b, Asalto a) {
		String quien = Parcelas.nombre(a.pirata);
		Vinculos.termina(b.dueno, a.pirata, a.nombre, a.botin);
		ServerPlayer dueno = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
		if (dueno == null) {
			int n = a.botin.size();
			Parcelas.cambiar(b.dueno, c -> c.avisos.add("&e" + quien + " &fasaltó tu base" + (n == 0 ? " y no ha robado nada" : " y se llevó &e" + n + (n == 1 ? " pila" : " pilas")) + "&f. Ya vuelve a estar protegida"));
			return;
		}
		var texto = Texto.aviso("&fTu base vuelve a estar protegida. &e" + quien + (a.botin.isEmpty() ? " &fno ha robado nada" : " &fse ha llevado: "));
		for (int i = 0; i < a.botin.size(); i++) {
			texto.append(Texto.de(i == 0 ? "&e" : "&f, &e")).append(a.botin.get(i));
		}
		dueno.sendSystemMessage(texto);
	}

	/** Con la base abierta, el pirata abre puertas y registra cofres. @return null si no es cosa suya */
	static InteractionResult usar(ServerPlayer j, InteractionHand mano, BlockHitResult golpe) {
		ServerLevel nivel = j.level();
		BlockPos p = golpe.getBlockPos();
		Bases.Base b = Bases.en(nivel, p.getX(), p.getZ());
		if (b == null || suyo(b, j.getUUID()) == null) {
			return null;
		}
		BlockState e = nivel.getBlockState(p);
		if (e.is(BlockTags.DOORS) || e.is(BlockTags.TRAPDOORS) || e.is(BlockTags.FENCE_GATES) || e.is(BlockTags.BUTTONS) || e.getBlock() instanceof LeverBlock) {
			return mano == InteractionHand.MAIN_HAND ? e.useWithoutItem(nivel, j, golpe) : InteractionResult.SUCCESS;
		}
		if (e.is(Blocks.ENDER_CHEST) || HopperBlockEntity.getContainerAt(nivel, p) == null) {
			return null;
		}
		if (mano == InteractionHand.MAIN_HAND) {
			if (Formularios.usa(j) || VentanaDeMenu.usa(j)) {
				Botonera.mostrar(j, Saqueo.ELIGE, (id, inventario) -> new Saqueo(id, inventario, j, b, p.immutable()));
			} else {
				j.openMenu(new Registro(j, b, p.immutable()));
			}
		}
		return InteractionResult.SUCCESS;
	}

	private static final Lamina LAMINA = new Lamina("menu_pirateo.json", "pirateo");
	private static final int CLARO = 0xF4F7FF, SUAVE = 0xC4ECEA;

	private static String arte(String clave) {
		return LAMINA.datos.get(clave).getAsString();
	}

	private static MutableComponent cabecera(String fondo, String nombre, String frase) {
		return Component.empty().append(LAMINA.pieza(arte(fondo))).append(LAMINA.escribir("pirateo_nombre", 11, 42, nombre, CLARO)).append(LAMINA.escribir("pirateo_frase", 7, 42, frase, SUAVE));
	}

	/** Las tres pruebas. Las dibuja herramientas/generar_menu_pirateo.py. */
	private static final class Aparato extends Botonera {
		private static final int CHICO = 19, LADO_CHICO = 15, ENORME = 62, TECLA = 73, FIGURA = 40;
		/** La primera casilla del carril de la luz. */
		private static final int LUZ = 36;
		private final Prueba prueba;
		private int donde = -1;

		Aparato(int id, Inventory inventario, ServerPlayer j, Prueba prueba) {
			super(id, inventario, j);
			this.prueba = prueba;
			this.colocar();
		}

		private static String de(String lista, int n) {
			return LAMINA.datos.getAsJsonArray(lista).get(n).getAsString();
		}

		private static String frase(Prueba p) {
			if (!p.empezada) {
				return "Prueba de " + p.tipo.nombre.toLowerCase();
			}
			if (p.fallos > 0) {
				return "Ya no puedes fallar";
			}
			return switch (p.tipo) {
				case SECUENCIA -> p.mira ? "Memoriza los colores" : "Repite la secuencia";
				case PULSO -> "Para la luz en la verde";
				case REFLEJOS -> "Pulsa lo que se pide";
			};
		}

		static Component dibujo(Prueba p) {
			MutableComponent t = cabecera("prueba", "Piratear", frase(p)).append(LAMINA.centrar("pirateo_tiempo", 9, 155, quedan(p), CLARO));
			if (!p.empezada) {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonObject("explica").get(p.tipo.name().toLowerCase(Locale.ROOT)).getAsString())).append(LAMINA.centrar("pirateo_ronda", 11, 88, p.tipo.nombre, 0xFFD66B));
				for (int i = 0; i < p.tipo.explica.length; i++) {
					t.append(LAMINA.centrar("pirateo_linea" + i, 7.4, 88, p.tipo.explica[i], CLARO));
				}
				return t;
			}
			switch (p.tipo) {
				case SECUENCIA -> secuencia(t, p);
				case PULSO -> t.append(LAMINA.pieza(arte("pulso"))).append(LAMINA.pieza(de("rondas", p.ronda))).append(LAMINA.en(arte("zona"), 7 + 18 * p.zona, 18, 0xFFFFFF));
				case REFLEJOS -> {
					t.append(LAMINA.pieza(arte("reflejos"))).append(LAMINA.centrar("pirateo_pide", 9, 88, pide(p), CLARO)).append(LAMINA.pieza(de("cuenta", p.van)));
					for (int i = 0; i < 4; i++) {
						int x = 5 + 93 * (i % 2);
						t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("teclas").get(i).getAsJsonArray().get(p.colores.get(i).ordinal()).getAsString()))
							.append(LAMINA.en(LAMINA.datos.getAsJsonArray("figuras").get(i / 2).getAsJsonArray().get(p.figuras.get(i).ordinal()).getAsString(), x + 16, FIGURA, 0xFFFFFF));
					}
				}
			}
			return t;
		}

		private static void secuencia(MutableComponent t, Prueba p) {
			if (p.mira) {
				t.append(LAMINA.pieza(arte("muestra"))).append(LAMINA.centrar("pirateo_ronda", 11, 88, "Ronda " + (p.ronda + 1) + " de " + RONDAS.length, SUAVE));
				if (p.seVe >= 0) {
					t.append(LAMINA.en(de("enormes", p.serie.get(p.seVe).ordinal()), 57, ENORME, 0xFFFFFF));
				}
				return;
			}
			t.append(LAMINA.pieza(arte("mandos"))).append(LAMINA.pieza(de("luces", p.ronda)));
			int n = p.serie.size(), x = 88 - (CHICO * (n - 1) + LADO_CHICO) / 2;
			for (int i = 0; i < n; i++) {
				t.append(LAMINA.en(i < p.van ? de("chicas", p.serie.get(i).ordinal()) : arte("hueco"), x + CHICO * i, LADO_CHICO, 0xFFFFFF));
			}
		}

		@Override
		protected Component titulo(String frase) {
			return dibujo(this.prueba);
		}

		@Override
		protected void decir(String frase) {
		}

		/** Lleva la luz a esa casilla: es un objeto, así que basta con cambiarlo de sitio, sin volver a mandar el dibujo. */
		void mover(int casilla) {
			if (casilla != this.donde) {
				this.getContainer().setItem(LUZ + Math.max(0, this.donde), ItemStack.EMPTY);
				this.donde = casilla;
				this.poner();
				this.broadcastChanges();
			}
		}

		private void poner() {
			this.getContainer().setItem(LUZ + this.donde, this.callado(con(icono(Items.PAPER, " "), "pirata_luz")));
		}

		@Override
		protected void rellenar() {
			Prueba p = this.prueba;
			if (p == null) {
				return;
			}
			if (!p.empezada) {
				this.boton(PIE, 9, 1, this.callado(icono(Items.ENDER_EYE, "&fEmpezar")), Pirateo::listo);
			} else if (p.tipo == Tipo.PULSO) {
				this.donde = luz(p, ahora());
				this.poner();
				this.boton(FICHA, 9, 4, this.callado(icono(Items.PAPER, "&fParar")), Pirateo::parar, 5, 136.6, 166, 76);
			} else if (!p.mira) {
				for (int i = 0; i < 4; i++) {
					int n = i, columna = i % 2, fila = i / 2;
					this.boton(18 + 36 * fila + 5 * columna, 4, 4, this.callado(icono(Items.PAPER, Color.values()[n].pinta())), j -> pulsar(j, n + 1), 5 + 93 * columna, 55 + 81.6 * fila, TECLA, 76);
				}
			}
		}
	}

	/** Minecraft crea el menú antes de pedir su título: así sale con el dibujo desde el principio. */
	private static final class Registro implements MenuProvider {
		private final ServerPlayer jugador;
		private final Bases.Base base;
		private final BlockPos sitio;
		private Saqueo menu;

		Registro(ServerPlayer jugador, Bases.Base base, BlockPos sitio) {
			this.jugador = jugador;
			this.base = base;
			this.sitio = sitio;
		}

		@Override
		public AbstractContainerMenu createMenu(int id, Inventory inventario, Player quien) {
			return this.menu = new Saqueo(id, inventario, this.jugador, this.base, this.sitio);
		}

		@Override
		public Component getDisplayName() {
			return this.menu == null ? Component.empty() : this.menu.titulo(Saqueo.ELIGE);
		}
	}

	/** Lo que hay en un cofre, para elegir qué pilas llevarse. */
	private static final class Saqueo extends Botonera {
		private static final int POR_PAGINA = 45;
		static final String ELIGE = "Elige el botín";
		private final Bases.Base base;
		private final BlockPos sitio;
		private int pagina, paginas = 1;

		Saqueo(int id, Inventory inventario, ServerPlayer j, Bases.Base base, BlockPos sitio) {
			super(id, inventario, j);
			this.base = base;
			this.sitio = sitio;
			this.colocar();
		}

		// --- Con el modpack, su ventana (cliente/BotinPropio.java) ---

		@Override
		protected boolean enVentana() {
			return true;
		}

		@Override
		protected VentanaDeMenu ventana(String frase) {
			Asalto a = suyo(this.base, this.jugador.getUUID());
			VentanaDeMenu v = new VentanaDeMenu(this.jugador, "botin", "base", "Botín").dato("quedan", a == null ? 0 : a.quedan).dato("segundos", a == null ? 0 : Math.max(0, (a.hasta - ahora()) / 20));
			if (!frase.equals(ELIGE)) {
				v.dato("dice", frase);
			}
			Container c = HopperBlockEntity.getContainerAt(this.jugador.level(), this.sitio);
			for (int i = 0; c != null && i < c.getContainerSize(); i++) {
				if (!c.getItem(i).isEmpty()) {
					int n = i;
					ItemStack visto = c.getItem(i).copy();
					v.cosa(String.valueOf(i), "", null, visto, VentanaDeMenu.marcas("hay", i, "no", guarda(visto) ? 1 : null), List.of(() -> this.llevarse(n, visto)));
				}
			}
			for (int i = 0; a != null && i < a.pilas.size(); i++) {
				v.cosa("s" + i, "", null, a.pilas.get(i), VentanaDeMenu.marca("saco", i), List.of());
			}
			return v;
		}

		/** En Bedrock, con el mismo reparto que una tienda: se coge lo que se toca. */
		@Override
		protected Aspecto aspecto(String frase) {
			if (!this.tactil) {
				return null;
			}
			Asalto a = suyo(this.base, this.jugador.getUUID());
			int quedan = a == null ? 0 : a.quedan, segundos = a == null ? 0 : Math.max(0, (a.hasta - ahora()) / 20);
			List<Component> que = new ArrayList<>(List.of(
				linea("&7Toca un objeto para conseguirlo."), linea("&7Tiempo: &f" + (segundos >= 60 ? segundos / 60 + " min " + segundos % 60 + " s" : segundos + " s"))
			));
			if (a != null && !a.botin.isEmpty()) {
				MutableComponent lleva = linea("&7Ya tienes: &f").copy();
				for (int i = 0; i < a.botin.size(); i++) {
					lleva.append(i == 0 ? "" : ", ").append(a.botin.get(i));
				}
				que.add(lleva);
			}
			Aspecto l = Aspecto.taquilla(this.jugador, "base", "Botín", frase).sinNada("Está vacío", "ui/calvos/boton/cofre")
				.entrada(quedan == 1 ? "Puedes llevarte 1 pila" : "Puedes llevarte " + quedan + " pilas", "ui/calvos/boton/cofre", que, List.of());
			Container c = HopperBlockEntity.getContainerAt(this.jugador.level(), this.sitio);
			for (int i = 0; c != null && i < c.getContainerSize(); i++) {
				if (c.getItem(i).isEmpty()) {
					continue;
				}
				int n = i;
				ItemStack visto = c.getItem(i).copy();
				if (guarda(visto)) {
					l.articulo('x', "Lleno", Aspecto.cuantos(this.jugador, visto), Formularios.imagen(this.jugador, visto), List.of(linea("&cNo puedes llevártelo: contiene otros objetos.")), List.of(), false);
				} else {
					l.objeto(visto, () -> this.llevarse(n, visto));
				}
			}
			return l;
		}

		/** Se ve el sitio que queda para el botín. */
		@Override
		protected boolean inventario() {
			return true;
		}

		@Override
		protected Component titulo(String frase) {
			Asalto a = suyo(this.base, this.jugador.getUUID());
			int quedan = a == null ? 0 : a.quedan;
			if (!this.dibujado) {
				return Texto.de("&0&lBotín &8" + (this.tactil ? "-" : "·") + " &0" + (quedan == 0 ? "terminado" : quedan == 1 ? "queda 1 pila" : "quedan " + quedan + " pilas"));
			}
			MutableComponent t = cabecera("botin", "Botín", frase).append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("sacos").get(quedan).getAsString()));
			return this.paginas > 1 ? t.append(LAMINA.pieza(arte("flechas"))) : t;
		}

		@Override
		protected void decir(String frase) {
			this.jugador.sendSystemMessage(Texto.de("&f" + frase), true);
		}

		@Override
		protected void rellenar() {
			Container c = HopperBlockEntity.getContainerAt(this.jugador.level(), this.sitio);
			List<Integer> llenos = new ArrayList<>();
			for (int i = 0; c != null && i < c.getContainerSize(); i++) {
				if (!c.getItem(i).isEmpty()) {
					llenos.add(i);
				}
			}
			this.paginas = Math.max(1, (llenos.size() + POR_PAGINA - 1) / POR_PAGINA);
			this.pagina = Math.min(this.pagina, this.paginas - 1);
			for (int k = 0; k < POR_PAGINA && this.pagina * POR_PAGINA + k < llenos.size(); k++) {
				int n = llenos.get(this.pagina * POR_PAGINA + k);
				ItemStack visto = c.getItem(n).copy();
				this.muestra(9 + k, visto, List.of(guarda(visto) ? "&7No puedes llevártelo: contiene otros objetos" : "&eHaz clic para conseguirlo"), j -> this.llevarse(n, visto));
			}
			if (this.paginas > 1) {
				this.boton(7, 1, 1, icono(Items.ARROW, "&fAnterior"), j -> this.pasar(-1), 134, 17.4, 17.8, 11.2);
				this.boton(8, 1, 1, icono(Items.ARROW, "&fSiguiente"), j -> this.pasar(1), 153.4, 17.4, 17.8, 11.2);
			}
			if (llenos.isEmpty()) {
				this.getContainer().setItem(31, icono(Items.COBWEB, "&fEstá vacío"));
			}
		}

		private void pasar(int paso) {
			this.pagina = Math.floorMod(this.pagina + paso, this.paginas);
			this.contestar(ELIGE);
		}

		/** Una caja llena valdría por muchas pilas. */
		private static boolean guarda(ItemStack i) {
			return Block.byItem(i.getItem()) instanceof net.minecraft.world.level.block.ShulkerBoxBlock && i.has(DataComponents.CONTAINER) || i.has(DataComponents.BUNDLE_CONTENTS);
		}

		private void llevarse(int n, ItemStack visto) {
			Asalto a = suyo(this.base, this.jugador.getUUID());
			Container c = HopperBlockEntity.getContainerAt(this.jugador.level(), this.sitio);
			if (a == null || a.quedan <= 0 || c == null || n >= c.getContainerSize()) {
				this.cerrar();
				return;
			}
			ItemStack hay = c.getItem(n);
			if (!ItemStack.matches(hay, visto)) {
				this.contestar("Ya no está");
				return;
			}
			if (guarda(hay)) {
				this.contestar("No puedes: guarda objetos");
				return;
			}
			if (this.jugador.getInventory().getNonEquipmentItems().stream().noneMatch(ItemStack::isEmpty)) {
				this.contestar(Compras.lleno(this.jugador));
				return;
			}
			ItemStack suya = c.removeItemNoUpdate(n);
			c.setChanged();
			a.botin.add(suya.getHoverName().copy().append(suya.getCount() > 1 ? " ×" + suya.getCount() : ""));
			a.pilas.add(suya.copy());
			this.jugador.getInventory().add(suya);
			if (a.quedan-- == BOTIN) {
				Bases.asaltada(this.base);
			}
			if (a.quedan == 0) {
				this.cerrar();
			} else {
				this.contestar(a.quedan == 1 ? "Queda 1 pila" : "Quedan " + a.quedan + " pilas");
			}
		}
	}

	/** Lo que se le contesta al comprar uno en la armería. */
	static String comprar(ServerPlayer j) {
		if (Bases.de(j.getUUID()).piratas >= LLEVA) {
			return "Ya llevas " + LLEVA + " aparatos.";
		}
		if (PRECIO > Parcelas.cuenta(j.getUUID()).monedas) {
			return Compras.faltan(j, PRECIO);
		}
		Bases.sumarPirata(j.getUUID());
		j.sendSystemMessage(Texto.aviso("&aYa tienes un aparato pirata. &fPara usarlo, entra en la base de otro jugador conectado y escribe &e/base"));
		return Compras.hecha(j, PRECIO);
	}
}
