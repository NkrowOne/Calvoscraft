package gg.calvos.craft.cliente;

import com.mojang.authlib.GameProfile;
import com.mojang.math.Transformation;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.cliente.VentanaPropia.Boton;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.core.ClientAsset;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.phys.AABB;

/**
 * Los menús con objetos que aquí tienen su propia ventana en lugar de un cofre (juego/VentanaDeMenu.java), y lo que comparten: los objetos de verdad, sus casillas, los botones y los clics.
 * Al servidor solo se le dice qué cosa se ha pulsado y cuál de sus botones. Mientras contesta se sigue viendo lo mismo.
 */
abstract class MenuPropio extends VitrinaPropia {
	/** Los botones que no manda el servidor: lo que hacen. */
	private final Map<Boton, Runnable> nuestros = new IdentityHashMap<>();
	private final Map<Boton, ItemStack> objetos = new IdentityHashMap<>();
	/** El que está bajo el ratón: su descripción sale encima de todo. */
	ItemStack apuntado = ItemStack.EMPTY;
	/** El botón que había bajo el ratón al terminar el fotograma anterior: en este, aún no están en su sitio. */
	private Boton senalado;

	MenuPropio(VentanaPropia ventana, Map<String, String> marcas) {
		super(ventana, marcas);
	}

	static MenuPropio de(VentanaPropia v, Map<String, String> marcas) {
		return switch (marcas.get("menu")) {
			case "tumba" -> new TumbaPropia(v, marcas);
			case "tienda" -> new TiendaPropia(v, marcas);
			case "inmobiliaria" -> new InmobiliariaPropia(v, marcas);
			case "taller" -> new TallerPropio(v, marcas);
			case "calvomatica" -> new CalvomaticaPropia(v, marcas);
			case "postes" -> new PostesPropio(v, marcas);
			case "sebusca" -> new SeBuscaPropia(v, marcas);
			case "obra" -> new ObraPropia(v, marcas);
			case "buzon" -> new BuzonPropio(v, marcas);
			case "ivy" -> new IvyPropia(v, marcas);
			case "botin" -> new BotinPropio(v, marcas);
			case "recetas" -> new RecetasPropias(v, marcas);
			case "muebles" -> new MueblesPropios(v, marcas);
			case "misiones" -> new MisionesPropias(v, marcas);
			case "mision" -> new MisionPropia(v, marcas);
			case "semana" -> new SemanaPropia(v, marcas);
			case "progresos" -> new ProgresosPropios(v, marcas);
			default -> null;
		};
	}

	@Override
	final float[] pintar(Pintor p, Boton salida) {
		this.apuntado = ItemStack.EMPTY;
		this.senalado = super.senalada(this.ventana.botones());
		this.ventana.botones().forEach(b -> b.visible = false);
		float[] sitio = this.dibujar(p, salida);
		if (!this.apuntado.isEmpty()) {
			Minecraft mc = Minecraft.getInstance();
			this.ventana.lienzo.setTooltipForNextFrame(mc.font, Screen.getTooltipFromItem(mc, this.apuntado), this.apuntado.getTooltipImage(), Math.round(this.ventana.ratonX * p.unidad()), Math.round(this.ventana.ratonY * p.unidad()));
		}
		return sitio;
	}

	@Override
	final Boton senalada(List<Boton> l) {
		return l.contains(this.senalado) ? this.senalado : null;
	}

	/** Si el ratón está sobre ese botón. El juego no lo sabe (isHovered): los dibuja la ventana, no él. */
	final boolean encima(Boton b) {
		return b == this.senalado;
	}

	/** Solo se pulsa lo que se dibuje. @return dónde queda el panel */
	abstract float[] dibujar(Pintor p, Boton salida);

	// ---- Lo que se pulsa ----

	/** Un botón que no viene del servidor. */
	final Boton nuevo(String dice, Runnable hacer) {
		Boton b = this.ventana.boton(new ActionButton(new CommonButtonData(Component.literal(dice), 100), Optional.empty()));
		this.nuestros.put(b, hacer);
		List<Boton> l = new ArrayList<>(this.ventana.botones());
		l.add(b);
		this.ventana.cambiar(l);
		return b;
	}

	@Override
	boolean pulsar(Boton b) {
		Runnable hacer = this.nuestros.get(b);
		if (hacer != null) {
			hacer.run();
			return true;
		}
		return b.marcas.containsKey("pieza") && this.alPulsar(b);
	}

	/** Un clic en una cosa de las que manda el servidor. */
	boolean alPulsar(Boton b) {
		return true;
	}

	/** Se lo dice al servidor. @param cosa la suya, o el nombre del botón si no es de ninguna. @param cual qué botón de los de esa cosa */
	final void tocar(String cosa, int cual) {
		this.decir(cosa, t -> t.putInt("cual", cual));
	}

	/** Lo que se ha escrito en una casilla. */
	final void escribir(String cosa, String texto) {
		this.decir(cosa, t -> t.putString("texto", texto));
	}

	private void decir(String cosa, Consumer<CompoundTag> que) {
		ClickEvent e = this.ventana.botones().stream().filter(b -> b.marcas.containsKey("tocar")).findFirst().flatMap(Boton::manda).orElse(null);
		if (e instanceof ClickEvent.Custom c && c.payload().orElse(null) instanceof CompoundTag de) {
			CompoundTag t = de.copy();
			t.putString("cosa", cosa);
			que.accept(t);
			if (this.elegida != null) {
				t.putString("mira", this.elegida.marcas.get("pieza"));
			}
			this.ventana.runAction(Optional.of(new ClickEvent.Custom(c.id(), Optional.of(t))), DialogAction.CLOSE);
		}
	}

	// ---- Los vecinos ----

	/** Un vecino, como en la calle: con su piel y lo que lleva en la cabeza. */
	static AvatarRenderState vecino(String cual) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return null;
		}
		AvatarRenderState s = CapaEspalda.solo(mc.player);
		s.skin = PlayerSkin.insecure(new ClientAsset.ResourceTexture(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "entity/vecino_" + cual)), null, null, PlayerModelType.WIDE);
		s.showHat = s.showJacket = s.showLeftSleeve = s.showRightSleeve = true;
		mc.getItemModelResolver().updateForLiving(s.headItem, objeto("vecinos/" + cual), ItemDisplayContext.HEAD, mc.player);
		return s;
	}

	/** Hasta dónde llega lo que lleva en la cabeza, en bloques desde el suelo: la antena de Berto sube más que la boina de Gus. */
	static float alto(String vecino) {
		AABB m = new Figura(objeto("vecinos/" + vecino), ItemDisplayContext.HEAD, Transformation.IDENTITY).medidas;
		// Del cuello para arriba, como lo coloca Minecraft.
		return Math.max(1.92F, m == null ? 0 : 1.406F + .9375F * (.25F + .625F * (float) m.maxY));
	}

	private static final int PAPEL = 0xFFFFFBF0, PAPEL2 = 0xFFF1E6CD, LETRA = 0xFF33261A;
	private static final float RENGLON = 14;
	/** Lo que se tarda en escribir una letra y en olvidar lo último que se ha dicho, en milisegundos. */
	private static final int ESCRIBE = 13, OLVIDA = 1500;
	/** Lo último que se ha dicho. Cada vez que el servidor contesta, la ventana es otra: lo que ya se ha leído no se repite. */
	private static String dicho = "";
	private static long dichoDesde, dichoVisto;

	/** Lo que dice alguien, letra a letra. @param x y los tres siguientes, el hueco que tiene. @param px y py, su boca: a la derecha del hueco o debajo de él */
	final void bocadillo(Pintor p, String t, float x, float y, float w, float h, float px, float py) {
		long ahora = Util.getMillis();
		if (!t.equals(dicho) || ahora - dichoVisto > OLVIDA) {
			dicho = t;
			dichoDesde = ahora;
		}
		dichoVisto = ahora;
		boolean alLado = px > x + w;
		List<String> l = p.partir("fina_12", t, w - 24, 8);
		float ancho = Math.max(60, l.stream().mapToInt(q -> p.mide("fina_12", q)).max().orElse(0) + 24), alto = l.size() * RENGLON + 14;
		float bx = alLado ? x + w - ancho : Mth.clamp(px - ancho / 2, x, x + w - ancho), by = alLado ? Mth.clamp(py - alto * .62F, y, Math.max(y, y + h - alto)) : Math.max(y, y + h - alto);
		p.caja(bx, by + 2.5F, ancho, alto, 9, 0x58000000);
		p.caja(bx, by, ancho, alto, 9, PAPEL, PAPEL2, false);
		for (int i = 0; i < 4; i++) { // La punta, a escalones.
			if (alLado) {
				float medio = Mth.clamp(py, by + 13, by + alto - 13);
				p.caja(bx + ancho - .5F + 2 * i, medio - 5.5F + 1.5F * i, 2.3F, 10 - 2.6F * i, 0, ARGB.srgbLerp((medio - by) / alto, PAPEL, PAPEL2));
			} else {
				p.caja(Mth.clamp(px, bx + 14, bx + ancho - 14) - 6 + 1.5F * i, by + alto - .5F + 2 * i, 12 - 3 * i, 2.3F, 0, PAPEL2);
			}
		}
		int letras = (int) ((ahora - dichoDesde) / ESCRIBE);
		for (int i = 0; i < l.size() && letras > 0; i++) {
			String q = l.get(i);
			p.texto("fina_12", letras >= q.length() ? q : q.substring(0, letras), bx + 12, by + 17.5F + i * RENGLON, LETRA);
			letras -= q.length();
		}
	}

	// ---- Los jugadores ----

	private final Map<Boton, Supplier<PlayerSkin>> pieles = new IdentityHashMap<>();

	/** El aspecto del jugador de ese botón, que viaja en su cabeza: el que ve todo el mundo si está en línea; si no, el último que llevaba. */
	final PlayerSkin piel(Boton b) {
		return this.pieles.computeIfAbsent(b, q -> {
			Minecraft mc = Minecraft.getInstance();
			ResolvableProfile de = this.objeto(q).get(DataComponents.PROFILE);
			if (de == null) {
				PlayerSkin s = DefaultPlayerSkin.getDefaultSkin();
				return () -> s;
			}
			GameProfile g = de.partialProfile();
			var esta = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(g.id());
			return esta != null ? esta::getSkin : mc.getSkinManager().createLookup(g, false);
		}).get();
	}

	// ---- El color de la escena ----

	private int tono, antes;
	private long desde;

	/** La luz de la escena: de un color a otro pasa poco a poco. */
	final int luz(int color) {
		if (color != this.tono) {
			this.antes = this.tono == 0 ? color : this.tono;
			this.tono = color;
			this.desde = Util.getMillis();
		}
		return ARGB.srgbLerp(Mth.clamp((Util.getMillis() - this.desde) / CAMBIA, 0, 1), this.antes, this.tono);
	}

	// ---- Lo que se gana ----

	/** Una cantidad de monedas. @param que por qué, encima */
	static void paga(Pintor p, String que, int cuanto, float x, float y, float w, float h) {
		celda(p, x, y, w, h, 0);
		p.desde("fina_10", que, x + 11, y + h / 2 - 5, w - 18, VentanaPropia.SUAVE);
		Monedas.fijas(p, cuanto, x + 10 + Monedas.todo(cuanto, 15), y + h / 2 + 13, 15);
	}

	/** Un regalo, con su dibujo. @param cuando cuándo se gana, o qué se hace con él. @param ya si es ahora, y no más adelante */
	final void regalo(Pintor p, Boton b, ItemStack i, String nombre, String cuando, boolean ya, float x, float y, float w, float h) {
		celda(p, x, y, w, h, ya ? 1 : 0);
		float lado = h - 8;
		int halo = Math.round(h * 1.5F);
		p.imagenDe("escena/brillo", x + 4 + lado / 2 - halo / 2F, y + h / 2 - halo / 2F, halo, halo, ARGB.color(ya ? 150 : 70, VentanaPropia.ORO));
		p.objeto(i, x + 5 + lado / 2, y + h / 2, Math.round(lado * .88F));
		p.desde("fina_10", cuando, x + lado + 13, y + h / 2 - 5, w - lado - 19, ya ? VentanaPropia.VERDE : VentanaPropia.SUAVE);
		Parrafo.enLinea(p, "gruesa_10", nombre, x + lado + 13, y + h / 2 + 9.5F, w - lado - 21, ya ? VentanaPropia.ORO : VentanaPropia.BLANCO, this.ventana.lleva());
		if (b != null) {
			this.leer(b, i, x, y, w, h);
		}
	}

	private static void celda(Pintor p, float x, float y, float w, float h, float luz) {
		p.caja(x, y, w, h, 8, 0x48060A1C);
		p.borde(x, y, w, h, 8, 1, ARGB.srgbLerp(luz, 0x24FFFFFF, 0xC0FFCC4D));
	}

	/** Los capítulos de una historia: los hechos, llenos; el que toca, a medio encender. */
	static void puntos(Pintor p, int hechos, int de, boolean toca, float x, float y, float lado, float paso) {
		float late = .5F + .5F * Mth.sin(Util.getMillis() / 320F);
		for (int i = 0; i < de; i++) {
			float cx = x + i * paso;
			if (i < hechos) {
				p.caja(cx, y, lado, lado, lado / 2, 0xFFFFE08A, VentanaPropia.ORO, false);
			} else {
				p.caja(cx, y, lado, lado, lado / 2, 0x70060A1C);
				p.borde(cx, y, lado, lado, lado / 2, 1, i == hechos && toca ? ARGB.srgbLerp(late, 0x90FFCC4D, 0xFFFFE9A8) : 0x60FFFFFF);
			}
		}
	}

	/** «3 de 10» y su barra. */
	static void avance(Pintor p, Map<String, String> m, float x, float base, float w) {
		String t = m.get("lleva");
		float an = p.mide("gruesa_10", t), va = Integer.parseInt(m.getOrDefault("lleno", "0")) / 100F;
		barra(p, x, base - 7, w - an - 9, 7, va, va >= 1 ? VentanaPropia.VERDE : VentanaPropia.ORO);
		p.texto("gruesa_10", t, x + w - an, base, VentanaPropia.ORO);
	}

	// ---- Los objetos ----

	/** El de verdad: viaja en la descripción del botón. */
	final ItemStack objeto(Boton b) {
		return this.objetos.computeIfAbsent(b, q -> {
			ItemStack i = q.getMessage().getStyle().getHoverEvent() instanceof HoverEvent.ShowItem s ? s.item().create() : ItemStack.EMPTY;
			if (!i.isEmpty() && q.marcas.containsKey("lote")) {
				i.setCount(Integer.parseInt(q.marcas.get("lote")));
			}
			return i;
		});
	}

	private final Map<Boton, Figura> figuras = new IdentityHashMap<>();
	private final Map<Boton, AvatarRenderState> vestidos = new IdentityHashMap<>();

	/** Dónde se lleva puesto, o null si no es ropa ni armadura. */
	static EquipmentSlot seViste(ItemStack i) {
		Equippable e = i.get(DataComponents.EQUIPPABLE);
		return e == null || e.assetId().isEmpty() || e.slot().getType() != EquipmentSlot.Type.HUMANOID_ARMOR ? null : e.slot();
	}

	/** Uno mismo con todo eso: la armadura puesta, la primera arma en una mano y el escudo en la otra. */
	private static AvatarRenderState vestido(LocalPlayer yo, List<ItemStack> cosas) {
		AvatarRenderState s = CapaEspalda.solo(yo);
		ItemModelResolver r = Minecraft.getInstance().getItemModelResolver();
		for (ItemStack i : cosas) {
			EquipmentSlot donde = seViste(i);
			if (donde == EquipmentSlot.HEAD) {
				s.headEquipment = i;
			} else if (donde == EquipmentSlot.CHEST) {
				s.chestEquipment = i;
			} else if (donde == EquipmentSlot.LEGS) {
				s.legsEquipment = i;
			} else if (donde == EquipmentSlot.FEET) {
				s.feetEquipment = i;
			} else if (i.has(DataComponents.BLOCKS_ATTACKS) && s.leftHandItemStack.isEmpty()) {
				s.leftHandItemStack = i;
				s.leftArmPose = HumanoidModel.ArmPose.ITEM;
				r.updateForLiving(s.leftHandItemState, i, ItemDisplayContext.THIRD_PERSON_LEFT_HAND, yo);
			} else if (i.getMaxStackSize() == 1 && s.rightHandItemStack.isEmpty()) {
				s.rightHandItemStack = i;
				s.rightArmPose = HumanoidModel.ArmPose.ITEM;
				r.updateForLiving(s.rightHandItemState, i, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, yo);
			}
		}
		return s;
	}

	/** Lo que se ve sobre la tarima: la armadura, puesta; lo demás, tal como es. @param lleva lo que va con ello. @param ancha la mitad de lo que mide ella. @param cabe hasta dónde puede subir */
	final void posar(Pintor p, Boton b, List<Boton> lleva, float x, float y, float w, float h, float medio, float pies, float ancha, float cabe) {
		LocalPlayer yo = Minecraft.getInstance().player;
		List<ItemStack> cosas = lleva.isEmpty() ? List.of(this.objeto(b)) : lleva.stream().map(this::objeto).toList();
		if (yo != null && cosas.stream().anyMatch(i -> seViste(i) != null)) {
			float bloque = cabe / 2.1F;
			sombra(p, medio, pies, bloque);
			// Las alas se ven por detrás.
			boolean alas = cosas.stream().anyMatch(i -> i.has(DataComponents.GLIDER));
			this.personaje(p, this.vestidos.computeIfAbsent(b, q -> vestido(yo, cosas)), x, y, w, h, medio, pies, bloque, AurasPropias.CABECEO, this.vuelta() + (alas ? 150 : 0), true);
			return;
		}
		Figura f = this.figuras.computeIfAbsent(b, q -> new Figura(this.objeto(q)));
		AABB m = f.medidas;
		if (m != null) {
			float cabeceo = AurasPropias.CABECEO, largo = (float) Math.hypot(m.getXsize(), m.getZsize()), mide = (float) m.getYsize() * Mth.cos(cabeceo * Mth.DEG_TO_RAD) + largo * .5F * Mth.sin(cabeceo * Mth.DEG_TO_RAD);
			float bloque = Math.min(cabe / mide, TARIMA * ancha * .62F / largo);
			sombra(p, medio, pies, largo * bloque * .9F);
			this.centrada(p, f, x, y, w, h, medio, pies, bloque, cabeceo, this.vuelta() + frente(this.objeto(b)));
		}
	}

	/** Cuánto hay que volver un objeto para verlo por delante: los escudos enseñan el asa. */
	static float frente(ItemStack i) {
		return i.has(DataComponents.BLOCKS_ATTACKS) ? 180 : 0;
	}

	/** La casilla de un objeto que se puede pulsar o, al menos, leer. @param vivo si se ilumina al pasar por encima */
	final void casilla(Pintor p, Boton b, ItemStack i, float x, float y, float lado, boolean vivo) {
		this.leer(b, i, x, y, lado, lado);
		float e = vivo ? this.destaca(b) : 0, baja = vivo ? 1.5F * b.hundido : 0;
		if (e > .02F) { // La elegida sale hacia delante.
			x -= SALE * e;
			y -= SALE * e;
			lado += 2 * SALE * e;
			p.velo(x - 12, y - 7, lado + 24, lado + 22, ARGB.color(Math.round(235 * e), 0xFF000000));
		}
		hueco(p, x, y, lado, b.sobre * (1 - e) + .3F * e, vivo);
		if (e > .02F) {
			p.caja(x + 1, y + 1, lado - 2, lado - 2, 6, ARGB.color(Math.round(255 * e), VentanaPropia.OTRO), ARGB.color(Math.round(255 * e), VentanaPropia.OTRO2), false);
		}
		if (b.marcas.containsKey("no")) { // Este no vale para lo que se está eligiendo.
			p.objeto(i, x + lado / 2, y + baja + lado / 2, Math.round(lado * .74F), APAGADO);
			p.icono("cerrar", x + lado - 9, y + 9, 8, 0xFFFF938A);
		} else {
			objeto(p, i, x, y + baja, lado);
		}
	}

	/** Por qué color se multiplica lo que ahora no se puede elegir o comprar. */
	static final int APAGADO = 0xFF5E5C6A;

	/** Al pasar por ahí se lee la descripción de ese objeto. */
	final void leer(Boton b, ItemStack i, float x, float y, float w, float h) {
		b.visible = true;
		this.ventana.colocar(b, x, y, w, h);
		if (this.ventana.apunta() && b.isMouseOver(this.ventana.ratonX * this.ventana.medida(), this.ventana.ratonY * this.ventana.medida())) {
			this.apuntado = i;
		}
	}

	/** El hueco de un objeto. @param sobre lo iluminado que está, de 0 a 1 */
	static void hueco(Pintor p, float x, float y, float lado, float sobre, boolean vivo) {
		float luz = vivo ? sobre : .35F * sobre;
		p.caja(x, y, lado, lado, 7, ARGB.srgbLerp(.45F, VentanaPropia.HUNDIDA, 0xFF000000), ARGB.srgbLerp(.35F + .5F * luz, VentanaPropia.HUNDIDA, VentanaPropia.CARTA2), false);
		p.borde(x, y, lado, lado, 7, 1, ARGB.srgbLerp(luz, ARGB.srgbLerp(.30F, VentanaPropia.LINEA, VentanaPropia.HUNDIDA), 0xFFFFFFFF));
	}

	/** Un objeto en su casilla: cuántos hay y, si se gasta, lo que le queda. */
	static void objeto(Pintor p, ItemStack i, float x, float y, float lado) {
		if (i.isEmpty()) {
			return;
		}
		p.objeto(i, x + lado / 2, y + lado / 2, Math.round(lado * .74F));
		if (i.isBarVisible()) {
			float w = lado - 14;
			p.caja(x + 7, y + lado - 8, w, 3, 1.5F, 0xE0060A1C);
			p.caja(x + 7, y + lado - 8, Math.max(2, w * i.getBarWidth() / 13F), 3, 1.5F, ARGB.opaque(i.getBarColor()));
		}
		if (i.getCount() > 1) {
			String letra = lado >= 36 ? "gruesa_13" : "gruesa_10", n = String.valueOf(i.getCount());
			p.contorno(letra, n, x + lado - 5 - p.mide(letra, n) / 2F, y + lado - 5, 1.3F, 0xFFFFFFFF);
		}
	}

	/** El botón grande. @param que de qué color y qué dice: «ORO Aceptar» */
	final void accion(Pintor p, Boton b, String que, float x, float y, float w, float h) {
		int corte = que.indexOf(' ');
		this.macizo(p, b, switch (que.substring(0, corte)) {
			case "ORO" -> Color.ORO;
			case "VERDE" -> Color.VERDE;
			case "GRIS" -> Color.GRIS;
			case "ROJO" -> Color.ROJO;
			default -> Color.OTRO; // En las tiendas, el servidor lo llama AZUL.
		}, que.substring(corte + 1), x, y, w, h);
	}

	final boolean hay(String marca) {
		return this.marcas.containsKey(marca);
	}

	final int cuanto(String marca) {
		return Integer.parseInt(this.marcas.getOrDefault(marca, "0"));
	}
}
