package gg.calvos.craft.juego;

import static gg.calvos.craft.juego.Ventanas.abrir;
import static gg.calvos.craft.juego.Ventanas.barra;
import static gg.calvos.craft.juego.Ventanas.boton;
import static gg.calvos.craft.juego.Ventanas.cifras;
import static gg.calvos.craft.juego.Ventanas.orden;
import static gg.calvos.craft.juego.Ventanas.principal;
import static gg.calvos.craft.juego.Ventanas.texto;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.juego.Ventanas.Cifra;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
 * Piratear el Centinela de una base: una prueba de memoria con colores, dentro de ella y con su dueño conectado y avisado. Quien la supera puede abrir puertas y llevarse unas pocas pilas de los cofres durante unos minutos.
 * El botín nunca sale por el cofre de verdad, sino por {@link Saqueo}, que lo cuenta.
 */
public final class Pirateo {
	static final int PRECIO = 300, LLEVA = 5, BOTIN = 5;
	private static final int PRUEBA = 60 * 20, ASALTO = 180 * 20, MIRAR = 20;
	private static final int[] RONDAS = {3, 4, 5};
	private static final long DIA = 24L * 60 * 60 * 1000, TREGUA = 7 * DIA;

	private enum Color {
		ROJO("&c", "Rojo", "red_dye"), VERDE("&a", "Verde", "lime_dye"), AZUL("&9", "Azul", "blue_dye"), AMARILLO("&e", "Amarillo", "yellow_dye");

		final String tinta, nombre, icono;

		Color(String tinta, String nombre, String icono) {
			this.tinta = tinta;
			this.nombre = nombre;
			this.icono = icono;
		}

		String pinta() {
			return this.tinta + "&l■ " + this.nombre;
		}
	}

	private static final class Prueba {
		Bases.Base base;
		int hasta, ronda, van;
		/** Hasta cuándo se enseña la serie, o 0 si ya la está repitiendo. */
		int mira;
		List<Color> serie = new ArrayList<>();
	}

	private static final class Asalto {
		UUID pirata;
		int hasta, quedan = BOTIN;
		final List<Component> botin = new ArrayList<>();
	}

	private static final Map<UUID, Prueba> PRUEBAS = new HashMap<>();
	private static final Map<Bases.Base, Asalto> ASALTOS = new HashMap<>();

	private Pirateo() {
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
			return "Esta base no se puede piratear otra vez hasta mañana.";
		}
		return null;
	}

	/** Al escribir /base o tocar el atril en la de otro. */
	static void menu(ServerPlayer j, Bases.Base b) {
		Asalto a = suyo(b, j.getUUID());
		if (a != null) {
			j.sendSystemMessage(Texto.aviso("&aLa base está abierta. &fAbre sus cofres: puedes llevarte &e" + a.quedan + (a.quedan == 1 ? " pila más" : " pilas más")));
			return;
		}
		if (seguir(j)) {
			return;
		}
		int lleva = Bases.de(j.getUUID()).piratas;
		String pega = pega(j, b);
		List<ActionButton> botones = new ArrayList<>();
		if (pega == null && lleva > 0) {
			botones.add(principal(boton("redstone_torch", "&c&lPiratear el Centinela", "&7Gastas un aparato y su dueño recibe un aviso", 220, orden("/base piratear"))));
		}
		abrir(
			j, "&lBase de " + Parcelas.nombre(b.dueno), true, DialogAction.CLOSE,
			List.of(cifras(new Cifra("Aparatos pirata", String.valueOf(lleva))), texto(
				pega != null ? "&f" + pega
					: lleva == 0 ? "&fPara piratear su Centinela necesitas un aparato pirata. Cuesta &e" + PRECIO + " monedas &fen la armería de la ciudad."
					: "&fRepite tres series de colores en un minuto. Si aciertas, tendrás 3 minutos para llevarte hasta " + BOTIN + " pilas de sus cofres."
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
		p.hasta = ahora() + PRUEBA;
		PRUEBAS.put(j.getUUID(), p);
		avisar(b, "&c&l¡Están pirateando tu Centinela! &e" + j.getGameProfile().name() + " &festá en &e" + j.getBlockX() + ", " + j.getBlockZ(), SoundEvents.BELL_BLOCK);
		ronda(j, p);
	}

	private static void ronda(ServerPlayer j, Prueba p) {
		p.serie.clear();
		p.van = 0;
		for (int i = 0; i < RONDAS[p.ronda]; i++) {
			// Nunca el mismo dos veces seguidas: una serie de tres iguales no es ninguna prueba.
			int salto = i == 0 ? j.getRandom().nextInt(4) : p.serie.getLast().ordinal() + 1 + j.getRandom().nextInt(3);
			p.serie.add(Color.values()[salto % 4]);
		}
		p.mira = ahora() + MIRAR * (p.serie.size() + 1);
		ensenar(j, p);
	}

	private static String quedan(Prueba p) {
		return Math.max(0, (p.hasta - ahora() + 19) / 20) + " s";
	}

	/** Con los gráficos del servidor, el aparato dibujado. @return si lo ha abierto */
	private static boolean dibujar(ServerPlayer j, Prueba p) {
		if (Formularios.usa(j) || !PaqueteRecursos.tiene(j)) {
			return false;
		}
		if (j.containerMenu instanceof Aparato a && a.prueba == p) {
			a.contestar("");
		} else {
			Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Aparato(id, inventario, j, p), Aparato.dibujo(p)));
		}
		return true;
	}

	private static void ensenar(ServerPlayer j, Prueba p) {
		if (dibujar(j, p)) {
			return;
		}
		abrir(
			j, "&lPiratear", true, DialogAction.NONE,
			List.of(cifras(new Cifra("Ronda", (p.ronda + 1) + " de " + RONDAS.length), new Cifra("Tiempo", quedan(p))), texto("&fMemoriza esta serie:\n\n" + p.serie.stream().map(Color::pinta).collect(Collectors.joining("&7  →  ")))),
			List.of(), List.of(principal(boton("ender_eye", "&a&lYa la tengo", null, 220, orden("/base repetir")))), boton("Cerrar", null, 100, null), 1
		);
	}

	private static void repetir(ServerPlayer j, Prueba p) {
		p.mira = 0;
		if (dibujar(j, p)) {
			return;
		}
		List<ActionButton> botones = new ArrayList<>();
		for (Color c : Color.values()) {
			botones.add(boton(c.icono, c.pinta(), null, 110, orden("/base color " + (c.ordinal() + 1))));
		}
		abrir(
			j, "&lPiratear", true, DialogAction.NONE,
			List.of(cifras(new Cifra("Ronda", (p.ronda + 1) + " de " + RONDAS.length), new Cifra("Tiempo", quedan(p))), barra(p.van, p.serie.size(), "&fRepite la serie: &e" + p.van + " de " + p.serie.size())),
			List.of(), botones, boton("Cerrar", null, 100, null), 2
		);
	}

	/** Vuelve a abrir la prueba que tenga a medias. @return si la tenía */
	private static boolean seguir(ServerPlayer j) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null) {
			return false;
		}
		repetir(j, p); // Sin enseñar otra vez la serie: si no, bastaría con cerrar y abrir.
		return true;
	}

	static void listo(ServerPlayer j) {
		seguir(j);
	}

	static void pulsar(ServerPlayer j, int cual) {
		Prueba p = PRUEBAS.get(j.getUUID());
		if (p == null || p.mira > 0) {
			return;
		}
		if (p.serie.get(p.van) != Color.values()[cual - 1]) {
			fallar(j, "&cColor equivocado. &fHas perdido el aparato y esta base sigue protegida");
			return;
		}
		sonar(j, SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F + 0.2F * p.van);
		p.van++;
		if (p.van < p.serie.size()) {
			repetir(j, p);
		} else if (++p.ronda < RONDAS.length) {
			ronda(j, p);
		} else {
			PRUEBAS.remove(j.getUUID());
			cerrar(j);
			Asalto a = new Asalto();
			a.pirata = j.getUUID();
			a.hasta = ahora() + ASALTO;
			ASALTOS.put(p.base, a);
			PiezaBase.repasar(j.level(), p.base);
			sonar(j, SoundEvents.PLAYER_LEVELUP, 1);
			j.sendSystemMessage(Texto.aviso("&aCentinela pirateado. &fTienes 3 minutos para abrir sus cofres y llevarte hasta &e" + BOTIN + " pilas"));
			avisar(p.base, "&c&l¡Han pirateado tu Centinela! &e" + j.getGameProfile().name() + " &fpuede robar en tus cofres durante 3 minutos. Las torretas están apagadas", SoundEvents.BELL_BLOCK);
		}
	}

	private static void fallar(ServerPlayer j, String porque) {
		Prueba p = PRUEBAS.remove(j.getUUID());
		cerrar(j);
		sonar(j, SoundEvents.NOTE_BLOCK_BASS.value(), 0.6F);
		j.sendSystemMessage(Texto.aviso(porque));
		if (p != null) {
			avisar(p.base, "&aTu base sigue protegida: &e" + j.getGameProfile().name() + " &fno ha conseguido piratearla", null);
		}
	}

	private static void cerrar(ServerPlayer j) {
		if (j.containerMenu instanceof Aparato) {
			j.closeContainer();
		} else if (!Formularios.usa(j)) {
			j.connection.send(net.minecraft.network.protocol.common.ClientboundClearDialogPacket.INSTANCE);
		}
	}

	private static void sonar(ServerPlayer j, SoundEvent cual, float tono) {
		j.connection.send(new ClientboundSoundPacket(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(cual), SoundSource.MASTER, j.getX(), j.getY(), j.getZ(), 1, tono, 0));
	}

	private static void avisar(Bases.Base b, String texto, SoundEvent sonido) {
		ServerPlayer dueno = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
		if (dueno != null) {
			dueno.sendSystemMessage(Texto.aviso(texto));
			if (sonido != null) {
				sonar(dueno, sonido, 1);
			}
		}
	}

	static void tick(MinecraftServer s) {
		int t = s.getTickCount();
		if (t % 10 != 0) {
			return;
		}
		for (UUID id : List.copyOf(PRUEBAS.keySet())) {
			Prueba p = PRUEBAS.get(id);
			ServerPlayer j = s.getPlayerList().getPlayer(id);
			if (j == null) {
				PRUEBAS.remove(id);
			} else if (!j.isAlive() || !p.base.dentro(j.getBlockX(), j.getBlockZ()) || Bases.en(j) != p.base) {
				fallar(j, "&cHas salido de la base. &fHas perdido el aparato");
			} else if (t > p.hasta) {
				fallar(j, "&cSe ha acabado el tiempo. &fHas perdido el aparato");
			} else if (p.mira > 0 && t > p.mira && !Formularios.usa(j)) {
				repetir(j, p);
			} else if (t % 20 == 0 && j.containerMenu instanceof Aparato a) {
				a.contestar(""); // El reloj
			}
		}
		PRUEBAS.values().forEach(p -> PiezaBase.chispas(s.overworld(), p.base));
		for (Iterator<Map.Entry<Bases.Base, Asalto>> it = ASALTOS.entrySet().iterator(); it.hasNext();) {
			var e = it.next();
			Asalto a = e.getValue();
			PiezaBase.humo(s.overworld(), e.getKey());
			ServerPlayer j = s.getPlayerList().getPlayer(a.pirata);
			if (j != null && j.isAlive() && t <= a.hasta && a.quedan > 0) {
				if (t % 40 == 0) {
					j.sendSystemMessage(Texto.de("&fBase abierta &e" + (a.hasta - t) / 20 + " s &7· &fPuedes llevarte &e" + a.quedan + (a.quedan == 1 ? " pila" : " pilas")), true);
				}
				continue;
			}
			it.remove();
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
		ServerPlayer dueno = CalvosCraft.servidor().getPlayerList().getPlayer(b.dueno);
		if (dueno == null) {
			int n = a.botin.size();
			Parcelas.cambiar(b.dueno, c -> c.avisos.add("&e" + quien + " &fasaltó tu base" + (n == 0 ? " y no se llevó nada" : " y se llevó &e" + n + (n == 1 ? " pila" : " pilas")) + "&f. Ya vuelve a estar protegida"));
			return;
		}
		var texto = Texto.aviso("&fTu base vuelve a estar protegida. &e" + quien + (a.botin.isEmpty() ? " &fno se ha llevado nada" : " &fse ha llevado: "));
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
			if (Formularios.usa(j)) {
				Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Saqueo(id, inventario, j, b, p.immutable()), Component.empty()), Saqueo.ELIGE);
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

	/** La prueba, con cuatro botones grandes. Los dibuja herramientas/generar_menu_pirateo.py. */
	private static final class Aparato extends Botonera {
		/** Cada cuánto va un color de la serie y cuánto mide, al enseñarla y al repetirla. */
		private static final int GRANDE = 31, LADO_GRANDE = 28, CHICO = 19, LADO_CHICO = 15;
		private final Prueba prueba;

		Aparato(int id, Inventory inventario, ServerPlayer j, Prueba prueba) {
			super(id, inventario, j);
			this.prueba = prueba;
			this.colocar();
		}

		static Component dibujo(Prueba p) {
			boolean mira = p.mira > 0;
			int n = p.serie.size();
			MutableComponent t = cabecera("prueba", "Piratear", mira ? "Memoriza la serie" : "Repite la serie")
				.append(LAMINA.centrar("pirateo_tiempo", 9, 155, quedan(p), CLARO)).append(LAMINA.pieza(arte(mira ? "muestra" : "mandos")));
			if (mira) {
				t.append(LAMINA.centrar("pirateo_ronda", 8, 88, "Ronda " + (p.ronda + 1) + " de " + RONDAS.length, SUAVE));
			} else {
				t.append(LAMINA.pieza(LAMINA.datos.getAsJsonArray("luces").get(p.ronda).getAsString()));
			}
			int paso = mira ? GRANDE : CHICO, lado = mira ? LADO_GRANDE : LADO_CHICO, x = 88 - (paso * (n - 1) + lado) / 2;
			for (int i = 0; i < n; i++) {
				String cual = mira || i < p.van ? LAMINA.datos.getAsJsonArray(mira ? "grandes" : "chicas").get(p.serie.get(i).ordinal()).getAsString() : arte("hueco");
				t.append(LAMINA.en(cual, x + paso * i, lado, 0xFFFFFF));
			}
			return t;
		}

		@Override
		protected Component titulo(String frase) {
			return dibujo(this.prueba);
		}

		@Override
		protected void decir(String frase) {
		}

		@Override
		protected void rellenar() {
			if (this.prueba.mira > 0) {
				this.boton(45, 9, 1, this.callado(icono(Items.ENDER_EYE, "&fYa la tengo")), Pirateo::listo, 5, 108, 166, 14.6);
				return;
			}
			for (Color c : Color.values()) {
				int n = c.ordinal(), columna = n % 2, fila = n / 2;
				this.boton(18 + 18 * fila + 5 * columna, 4, 2, this.callado(icono(Items.PAPER, c.pinta())), j -> pulsar(j, n + 1), 5 + 93 * columna, 55 + 36 * fila, 73, 33);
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
		static final String ELIGE = "Elige qué llevarte";
		private final Bases.Base base;
		private final BlockPos sitio;
		private int pagina, paginas = 1;

		Saqueo(int id, Inventory inventario, ServerPlayer j, Bases.Base base, BlockPos sitio) {
			super(id, inventario, j);
			this.base = base;
			this.sitio = sitio;
			this.colocar();
		}

		@Override
		protected Component titulo(String frase) {
			Asalto a = suyo(this.base, this.jugador.getUUID());
			int quedan = a == null ? 0 : a.quedan;
			if (!this.dibujado) {
				return Texto.de("&0&lBotín &8· &0" + (quedan == 0 ? "terminado" : quedan == 1 ? "queda 1 pila" : "quedan " + quedan + " pilas"));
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
				this.muestra(9 + k, visto, List.of(guarda(visto) ? "&7No puedes llevártelo: guarda otros objetos" : "&eHaz clic para llevártelo"), j -> this.llevarse(n, visto));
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
				this.contestar("Tu inventario está lleno");
				return;
			}
			ItemStack suya = c.removeItemNoUpdate(n);
			c.setChanged();
			a.botin.add(suya.getHoverName().copy().append(suya.getCount() > 1 ? " ×" + suya.getCount() : ""));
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
		int faltan = PRECIO - Parcelas.cuenta(j.getUUID()).monedas;
		if (faltan > 0) {
			return "Te faltan " + faltan + (faltan == 1 ? " moneda." : " monedas.");
		}
		Bases.sumarPirata(j.getUUID());
		j.sendSystemMessage(Texto.aviso("&aYa tienes un aparato pirata. &fPara usarlo, entra en la base de otro jugador y escribe &e/base"));
		return "Compra realizada: -" + PRECIO + ".";
	}
}
