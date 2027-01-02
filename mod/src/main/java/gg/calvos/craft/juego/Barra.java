package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import gg.calvos.craft.ciudad.Boceto;
import gg.calvos.craft.ciudad.Copa;
import gg.calvos.craft.ciudad.Vecinos;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import java.util.function.Consumer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * La barra del Casino, en el ala este, que atiende Manoli. Se toma allí mismo: las copas emborrachan ({@link Mareo}), y las tapas y el agua lo quitan.
 * No da ninguna ventaja al jugar, y nadie invita a una copa por apostar: solo es gratis el agua.
 * Los dibujos salen de herramientas/generar_barra.py; los que giran, de herramientas/generar_escaparate.py (PLATOS), con la misma clave.
 */
final class Barra {
	static final String CLAVE = "barra", QUIEN = "manoli", TITULO = "Barra del Casino";
	/** Lo que cuesta cada cosa. */
	private static final int SUAVE = 10, FUERTE = 20, ORUJO = 30, TAPA = 10, ACEITUNAS = 5;
	/** El mostrador entero y la botellería, en bloques: el puesto de ciudad.json solo cubre el centro. */
	private static final int OESTE = 28, ESTE = 38, DELANTE = 405, DETRAS = 406, ESTANTES = 409, SUELO = 75;
	private static final double ENCIMERA = 76.5;
	/** Desde qué tic puede Manoli preparar otra copa. */
	private static int libre;

	/** @param copas las que cuenta; en las tapas y el agua, las que quita @param hambre lo que alimenta, en medios puntos */
	private enum Cosa {
		CANA("Caña", "Fría y con dos dedos de espuma.", SUAVE, 1, 0),
		VINO("Vino tinto", "Una copa de crianza de la tierra.", SUAVE, 1, 0),
		SIDRA("Sidra", "Escanciada desde lo alto, sin derramar una gota.", SUAVE, 1, 0),
		RON("Ron con hielo", "Añejo, con una rodaja de lima.", FUERTE, 2, 0),
		WHISKY("Whisky", "De malta, con dos piedras de hielo.", FUERTE, 2, 0),
		ORUJO("Orujo de la casa", "Lo destila Manoli. No preguntes dónde.", Barra.ORUJO, 3, 0),
		ACEITUNAS("Aceitunas", "Rellenas de pimiento.", Barra.ACEITUNAS, 1, 2),
		BRAVAS("Patatas bravas", "Con salsa picante y alioli.", TAPA, 2, 5),
		CROQUETAS("Croquetas", "De jamón, crujientes por fuera.", TAPA, 2, 5),
		TORTILLA("Pincho de tortilla", "Con cebolla y poco cuajada.", TAPA, 2, 6),
		AGUA("Vaso de agua", "Con hielo.", 0, 99, 0);

		private final String nombre, que;
		private final int precio, copas, hambre;

		Cosa(String nombre, String que, int precio, int copas, int hambre) {
			this.nombre = nombre;
			this.que = que;
			this.precio = precio;
			this.copas = copas;
			this.hambre = hambre;
		}

		private String clave() {
			return this.name().toLowerCase();
		}

		private boolean copa() {
			return this.ordinal() <= ORUJO.ordinal();
		}

		private int pestana() {
			return this.copa() ? 0 : 1;
		}

		private String tipo() {
			return this == AGUA ? "Gratis" : !this.copa() ? "Tapa" : this.copas == 1 ? "Suave" : this.copas == 2 ? "Fuerte" : "Muy fuerte";
		}

		private int color() {
			return this == AGUA ? 0x8FD0F2 : !this.copa() ? 0xFFC98A : this.copas == 1 ? 0x9BE36B : this.copas == 2 ? 0xFFB347 : 0xFF7A6B;
		}

		private String ficha() {
			if (this == AGUA) {
				return this.que + " Quita el mareo por completo.";
			}
			String come = this.hambre == 0 ? "" : " Recupera " + (this.hambre % 2 == 0 ? this.hambre / 2 : this.hambre / 2 + ",5") + (this.hambre == 2 ? " punto" : " puntos") + " de hambre";
			return this.que + (!this.copa() ? come + " y baja el mareo." : this.copas == 1 ? " Te marea a partir de la tercera." : this.copas == 2 ? " Marea como dos suaves." : " Marea como tres suaves.");
		}

		private ItemStack icono() {
			ItemStack i = new ItemStack(Items.PAPER);
			i.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("calvoscraft", "barra/" + this.clave()));
			i.set(DataComponents.ITEM_NAME, Texto.de("&f" + this.nombre));
			return i;
		}
	}

	private Barra() {
	}

	/** Lo que hace un clic en el mostrador o en la botellería, o null si no es de la barra. */
	static Consumer<ServerPlayer> en(BlockPos p) {
		boolean mostrador = p.getZ() >= DELANTE && p.getZ() <= DETRAS && p.getY() <= SUELO + 1, estante = p.getZ() == ESTANTES && p.getY() <= SUELO + 5;
		return p.getX() >= OESTE && p.getX() <= ESTE && p.getY() >= SUELO && (mostrador || estante) ? Barra::abrir : null;
	}

	static void abrir(ServerPlayer j) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j)) {
			return;
		}
		Mostrador.visto(j, CLAVE);
		if (!MenuEscaparate.cabe(j)) {
			ventana(j, null);
			return;
		}
		String suya = Vecinos.fraseTienda(j, CLAVE), frase = suya.isEmpty() ? "¿Qué te pongo?" : suya;
		Tienda m = new Tienda(0, j.getInventory(), j);
		Botonera.mostrar(j, new SimpleMenuProvider((id, inventario, quien) -> new Tienda(id, inventario, j), m.titulo(frase)), frase);
	}

	/** Lo que cuesta lo más barato que se paga. */
	static int desde() {
		return Stream.of(Cosa.values()).mapToInt(c -> c.precio).filter(p -> p > 0).min().orElseThrow();
	}

	static LiteralArgumentBuilder<CommandSourceStack> ordenes(LiteralArgumentBuilder<CommandSourceStack> raiz) {
		return raiz.executes(c -> Comandos.desdeCasa(c, (j, x) -> {
			if (Mostrador.aMano(j, CLAVE)) {
				abrir(j);
			} else {
				Suerte.ir(j);
			}
		})).then(Commands.argument("cosa", StringArgumentType.word()).executes(c -> Comandos.desdeCasa(c, (j, x) -> pedir(j, StringArgumentType.getString(x, "cosa")))));
	}

	private static void pedir(ServerPlayer j, String cual) {
		if (!Sesion.iniciada(j) || Obra.impideVender(j) || !Mostrador.aMano(j, CLAVE)) {
			return;
		}
		Arrays.stream(Cosa.values()).filter(c -> c.clave().equals(cual)).findFirst().ifPresent(c -> ventana(j, tomar(j, c)));
	}

	/** Lo paga y se lo toma. @return lo que dice Manoli */
	private static String tomar(ServerPlayer j, Cosa c) {
		if (c.copa() && !Mareo.cabe(j, c.copas)) {
			Compras.sonar(j, false);
			return Mareo.cabe(j, 1) ? "Eso es mucho para como vas. Algo más suave." : "No te sirvo más. Toma agua, que es gratis.";
		}
		if (c.precio > 0 && !Parcelas.pagar(j.getUUID(), c.precio, TITULO)) {
			return Compras.faltan(j, c.precio);
		}
		Compras.sonar(j, true);
		if (c.copa() || c == Cosa.AGUA) {
			servir(j, c);
		}
		if (c.copa()) {
			Fiesta.suena(j, SoundEvents.GENERIC_DRINK.value(), 0.7F, 1);
			j.level().sendParticles(ParticleTypes.WAX_ON, j.getX(), j.getY() + 1.4, j.getZ(), 8, 0.3, 0.3, 0.3, 0.1);
			Mareo.beber(j, Casino::dentro, c.copas);
			int lleva = Mareo.lleva(j);
			return lleva < 3 ? "¡Salud! De momento andas recto." : lleva < 5 ? "¡Salud! Ya se te tuercen los pasos." : lleva < 7 ? "¡Salud! Menudo pedo llevas." : "¡Salud! Y ya no te sirvo más.";
		}
		boolean iba = Mareo.lleva(j) > 0;
		if (c == Cosa.AGUA) {
			Fiesta.suena(j, SoundEvents.GENERIC_DRINK.value(), 0.7F, 1.15F);
		} else {
			Fiesta.suena(j, SoundEvents.GENERIC_EAT.value(), 0.7F, 1);
			j.getFoodData().eat(c.hambre, 0.6F);
		}
		Mareo.despejar(j, c.copas);
		return !iba ? c == Cosa.AGUA ? "Agua fresca. Invita la casa." : "¡Buen provecho!" : Mareo.lleva(j) == 0 ? "¡Listo! Se te ha pasado el mareo." : "Come, que esto baja el pedo.";
	}

	/** La prepara y la deja un momento en la barra. Con otra a medias no empieza de nuevo: el efecto ya está dado. */
	private static void servir(ServerPlayer j, Cosa c) {
		int t = j.level().getServer().getTickCount();
		if (t < libre) {
			return;
		}
		libre = t + Copa.SE_BEBE + 10;
		JsonObject m = Boceto.DATOS.getAsJsonObject(CLAVE);
		Vecinos.hacer(j, QUIEN, "sirve");
		Copa.servir(j.level(), "vaso_" + c.clave(), new Vec3(m.get("x").getAsDouble(), ENCIMERA, DELANTE + 0.55), m.get("giro").getAsFloat(), () -> { });
	}

	// --- En ventanas, para quien no ve el escaparate ---------------------------------------------------------------

	private static void ventana(ServerPlayer j, String aviso) {
		Mostrador.visto(j, CLAVE);
		int tengo = Parcelas.cuenta(j.getUUID()).monedas;
		List<ActionButton> l = new ArrayList<>();
		for (Cosa c : Cosa.values()) {
			boolean puede = tengo >= c.precio;
			l.add(Ventanas.boton("calvoscraft:barra/" + c.clave(), (puede ? "&f" : "&7") + c.nombre + (c == Cosa.AGUA ? " · &aGratis" : (puede ? " · &e¤" : " · &c¤") + c.precio), "&7" + (c.copa() ? c.tipo() + ". " : "") + c.ficha(), 160, Ventanas.orden("/casino barra " + c.clave())));
		}
		Ventanas.tienda(j, CLAVE, TITULO, aviso, l, 2);
	}

	// --- El escaparate -----------------------------------------------------------------------------------------------

	private static final class Tienda extends MenuEscaparate {
		Tienda(int id, Inventory inventario, ServerPlayer j) {
			super(id, inventario, j, 0, null);
			this.colocar();
		}

		@Override
		protected String puesto() {
			return CLAVE;
		}

		@Override
		protected String nombre() {
			return "La barra"; // Entero no cabe junto a las monedas.
		}

		@Override
		protected String quien() {
			return QUIEN;
		}

		@Override
		protected List<String> pestanas() {
			return List.of("Copas", "Tapas y agua");
		}

		@Override
		protected List<Articulo> articulos() {
			return Arrays.stream(Cosa.values()).filter(c -> c.pestana() == this.pestana).map(c -> new Articulo(c.clave(), c.nombre, c.tipo(), c.color(), c.ficha(), c.icono(), c.clave(), -1, false)).toList();
		}

		private static Cosa cosa(Articulo a) {
			return Cosa.valueOf(a.clave().toUpperCase());
		}

		@Override
		protected int cuesta(Articulo a) {
			Cosa c = cosa(a);
			return c == Cosa.AGUA ? -1 : c.precio;
		}

		@Override
		protected String detalle(Articulo a) {
			return a.tipo();
		}

		@Override
		protected List<Accion> acciones(Articulo a) {
			Cosa c = cosa(a);
			String texto = c == Cosa.AGUA ? "Beber, es gratis" : (c.copa() ? "Beber por ¤" : "Comer por ¤") + c.precio;
			boolean puede = this.tengo() >= c.precio && (!c.copa() || Mareo.cabe(this.jugador, c.copas));
			return List.of(new Accion(texto, puede ? Tono.ORO : Tono.GRIS, j -> this.contestar(tomar(j, c))));
		}
	}
}
