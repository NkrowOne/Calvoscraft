package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Vecinos;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Cómo se ve cada línea del chat: la cara de quien habla, su título, su nombre y lo que dice; en los avisos, un icono delante.
 * Los dibujos salen de herramientas/generar_chat.py. Quien no tiene los gráficos del servidor, como en Bedrock, ve el texto de reserva.
 */
public final class Chat {
	private static final FontDescription LETRA = letra("chat"), GRUESA = letra("chat_nombre"), BOTON = letra("boton");
	/** Las letras de los botones, por lo que hay que corregir detrás de cada una. */
	private static final List<String> AVANCES = avances();
	/** El color de nombre que pone Solstice a quien no tiene un cargo (customname, en config.conf). */
	private static final TextColor COMUN = TextColor.fromRgb(0x6CEAFF);
	/** Un color para cada jugador: así se sigue una conversación de un vistazo. */
	private static final int[] NOMBRES = {0x7FD8FF, 0xFFB86B, 0x9BE88C, 0xFF9EC4, 0xC9A8FF, 0xFFE07A, 0x7EE8D0, 0xFF9A8A};
	/** Los colores de Minecraft, demasiado vivos sobre el paisaje, en el tono de los menús. */
	private static final Map<TextColor, TextColor> TONOS = Map.of(
		TextColor.YELLOW, TextColor.fromRgb(0xFFD76A), TextColor.GOLD, TextColor.fromRgb(0xFFB84D), TextColor.GREEN, TextColor.fromRgb(0x7CEBA0),
		TextColor.AQUA, TextColor.fromRgb(0x7FD8FF), TextColor.RED, TextColor.fromRgb(0xFF8F8F), TextColor.LIGHT_PURPLE, TextColor.fromRgb(0xF0A6FF),
		TextColor.GRAY, TextColor.fromRgb(0xB4BED6), TextColor.DARK_GRAY, TextColor.fromRgb(0x8C97B4)
	);

	/** Lo que se destaca con una banda de color detrás de la línea, por su icono. Son los avisos para todos y lo que va dirigido a quien lo lee: si se destacara todo, no destacaría nada. */
	private static final Map<String, Integer> BANDAS = Map.of("evento", 0x2B5C9E, "obra", 0xB27415, "nuevo", 0x23824A, "lugar", 0x23824A, "novedades", 0x23824A, "reinicio", 0xD23B42, "actualizacion", 0xB26A0C, "mencion", 0x6443C4);

	/** Los últimos en aparecer en el chat, del más antiguo al más reciente, y su color. */
	private static final Map<String, Integer> RECIENTES = new LinkedHashMap<>(16, 0.75F, true);

	/** Lo que acompaña al nombre de quien juega con el launcher. Sin los gráficos del servidor no se ve nada. */
	private static final Component LAUNCHER = Component.translatableWithFallback("calvoscraft.chat.launcher", "").withStyle(s -> s.withColor(0xFFFFFF).withoutShadow()
		.withClickEvent(new ClickEvent.OpenUrl(URI.create(CalvosEnlaces.MODPACK))).withHoverEvent(new HoverEvent.ShowText(Texto.de("&fJuega con CalvosCraft Launcher\n&7Haz clic para descargarlo"))));

	/** El escudo de los administradores. Sin los gráficos del servidor, y en Bedrock, se lee «Admin». */
	private static final Component ADMIN = Component.translatableWithFallback("calvoscraft.chat.admin", "§cAdmin§r ").withStyle(s -> s.withColor(0xFFFFFF).withoutShadow()
		.withHoverEvent(new HoverEvent.ShowText(Texto.de("&fAdministra CalvosCraft"))));

	private Chat() {
	}

	private static FontDescription letra(String cual) {
		return new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, cual));
	}

	/** El color depende del nombre, pero dos jugadores de una misma conversación nunca comparten el suyo. */
	private static synchronized int color(String nombre) {
		if (!RECIENTES.containsKey(nombre) && RECIENTES.size() == NOMBRES.length) {
			RECIENTES.remove(RECIENTES.keySet().iterator().next());
		}
		return RECIENTES.computeIfAbsent(nombre, n -> {
			int i = Math.floorMod(n.hashCode(), NOMBRES.length);
			while (RECIENTES.containsValue(NOMBRES[i])) {
				i = (i + 1) % NOMBRES.length;
			}
			return NOMBRES[i];
		});
	}

	static MutableComponent habla(Component cara, Component titulo, Component nombre, Component texto) {
		return Component.translatableWithFallback("calvoscraft.chat.habla", "%2$s%3$s §7»§r %4$s", cara, titulo, nombre, texto);
	}

	/** Lo que dice Ivy o un vecino. */
	public static MutableComponent vecino(String quien, String frase) {
		return vecino(quien, Texto.de("&f" + frase));
	}

	static MutableComponent vecino(String quien, Component frase) {
		boolean ivy = quien.equals("ivy");
		return habla(Component.translatableWithFallback("calvoscraft.cara." + quien, ""), Component.empty(), Component.literal(ivy ? "Ivy" : Vecinos.nombre(quien)).withColor(ivy ? 0xE79BFF : 0xFFD76A), frase);
	}

	/** Ivy con el casco puesto, sobre una banda naranja que cubre todas las líneas. Solo para las actualizaciones ({@link Reinicio}). */
	static MutableComponent deObras(Component frase) {
		return Component.empty().append(habla(Component.translatableWithFallback("calvoscraft.cara.obras", "§6§lCC §7» "), Component.empty(), Component.literal("Ivy").withColor(0xFFD76A), frase));
	}

	public static MutableComponent jugador(ServerPlayer j, Component texto) {
		return habla(cara(j), Caprichos.titulo(j.getUUID()), nombre(j), Component.empty().withColor(0xFFFFFF).append(texto));
	}

	/** Un icono y un espacio. @param reserva lo que ve quien no tiene los gráficos */
	static MutableComponent icono(String cual, String reserva) {
		return Component.translatableWithFallback("calvoscraft.icono." + cual, reserva);
	}

	/** El de quien entra por primera vez: su cara. */
	static MutableComponent recien(ServerPlayer j) {
		return Component.translatableWithFallback("calvoscraft.icono.nuevo", "§6§lCC §7» ", dibujo(j));
	}

	private static Component dibujo(ServerPlayer j) {
		return MutableComponent.create(new ObjectContents(new PlayerSprite(ResolvableProfile.createResolved(j.getGameProfile()), true), Optional.of(Component.empty())));
	}

	static Component cara(ServerPlayer j) {
		return Component.translatableWithFallback("calvoscraft.cara", "", dibujo(j));
	}

	/** «Launcher CalvosCraft» o «Minecraft Bedrock», con su icono, para la lista de jugadores de quien no tiene el modpack. */
	static Component letrero(ServerPlayer j) {
		String cual = Bedrock.es(j) ? "letrero_bedrock" : Acceso.conLauncher(j) ? "letrero" : null;
		return cual == null ? Component.empty() : Component.translatableWithFallback("calvoscraft.chat." + cual, "").withStyle(s -> s.withColor(0xFFFFFF).withoutShadow());
	}

	/** El escudo de quien administra, delante de su nombre; de los demás, nada. */
	static Component escudo(ServerPlayer j) {
		return Ordenes.admin(j) ? ADMIN : Component.empty();
	}

	/** Con el icono del launcher delante, junto a la cara, si juega con él, y el escudo si administra. */
	static Component nombre(ServerPlayer j) {
		Component nombre = j.getDisplayName().copy().withStyle(s -> s.withClickEvent(new ClickEvent.SuggestCommand("/mensaje " + j.getGameProfile().name() + " ")).withHoverEvent(new HoverEvent.ShowText(Texto.de("&fHaz clic para enviarle un mensaje privado"))));
		return Component.empty().append(Acceso.conLauncher(j) ? LAUNCHER : Component.empty()).append(escudo(j)).append(nombre);
	}

	/** Todo lo que llega al chat pasa por aquí: quien escribe un mensaje no tiene que hacer nada. */
	public static Component ajustar(ServerPlayer j, Component original) {
		Component mensaje = Fallos.vestir(SitioCompartido.vestir(j, original));
		if (Bedrock.es(j)) {
			return Bedrock.chat(j, mensaje);
		}
		// La señal de Xaero's Minimap (Bienvenida.java) no es un mensaje: no se toca.
		if (!PaqueteRecursos.tiene(j) || mensaje.getString().startsWith("§f§a§i§r")) {
			return mensaje;
		}
		MutableComponent linea = Component.empty().withStyle(s -> s.withFont(LETRA));
		if (paraEl(j, mensaje)) {
			linea.append(banda("mencion"));
		}
		if (esDeObras(mensaje)) {
			// Delante de todo, y no junto a la cara: así el modpack la reconoce (cliente/ChatPropio.java) y cubre todas las líneas. Dos veces, como la del reinicio.
			linea.append(banda("actualizacion")).append(banda("actualizacion"));
		}
		return linea.append(vestir(mensaje));
	}

	private static Component banda(String cual) {
		return Component.translatableWithFallback("calvoscraft.chat.banda", "").withStyle(s -> s.withColor(BANDAS.get(cual)).withoutShadow());
	}

	/** Un mensaje privado que recibe o uno en el que otro jugador escribe su nombre. */
	private static boolean paraEl(ServerPlayer j, Component mensaje) {
		if (mensaje.getContents() instanceof TranslatableContents t && t.getArgs().length == 4) {
			String nombre = j.getGameProfile().name();
			return switch (t.getKey()) {
				case "calvoscraft.chat.privado" -> !texto(t, 1).contains("Tú");
				case "calvoscraft.chat.habla" -> !dice(texto(t, 2), nombre) && dice(texto(t, 3), nombre);
				default -> false;
			};
		}
		return mensaje.getSiblings().stream().anyMatch(h -> paraEl(j, h));
	}

	private static boolean esDeObras(Component c) {
		return c.getContents() instanceof TranslatableContents t && (t.getKey().equals("calvoscraft.cara.obras") || t.getArgs().length == 4 && t.getArgs()[0] instanceof Component cara && esDeObras(cara))
			|| c.getSiblings().stream().anyMatch(Chat::esDeObras);
	}

	private static boolean dice(String texto, String nombre) {
		return Pattern.compile("(?i)(?<!\\w)" + Pattern.quote(nombre) + "(?!\\w)").matcher(texto).find();
	}

	private static String texto(TranslatableContents t, int cual) {
		return t.getArgs()[cual] instanceof Component c ? c.getString() : String.valueOf(t.getArgs()[cual]);
	}

	/** Lo que se puede pulsar y va entre corchetes sale como un botón, con una letra que lleva detrás su trozo (ver botones, en herramientas/generar_chat.py). */
	private static MutableComponent boton(Component c) {
		String texto = c.getStyle().getClickEvent() == null ? "" : c.getString();
		if (!texto.matches("\\[[^\\[\\]]+]")) {
			return null;
		}
		StringBuilder letras = new StringBuilder();
		for (char l : texto.replace(' ', '\u00a0').toCharArray()) {
			int grupo = 0;
			while (grupo < AVANCES.size() && AVANCES.get(grupo).indexOf(l) < 0) {
				grupo++;
			}
			if (grupo == AVANCES.size()) {
				return null;
			}
			letras.append(l).append((char) (0xE0F0 + grupo));
		}
		return Component.literal(letras.toString()).withStyle(c.getStyle().withColor(0xFFFFFF).withBold(null).withUnderlined(null).withoutShadow().withFont(BOTON));
	}

	private static List<String> avances() {
		try (InputStream e = Objects.requireNonNull(Chat.class.getResourceAsStream("/calvoscraft/boton.txt"))) {
			return new String(e.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static MutableComponent vestir(Component c) {
		MutableComponent boton = boton(c);
		if (boton != null) {
			return boton;
		}
		MutableComponent m = c.plainCopy();
		if (c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("calvoscraft.icono.")) {
			String cual = t.getKey().substring("calvoscraft.icono.".length());
			if (BANDAS.containsKey(cual)) {
				MutableComponent fondo = Component.empty().append(banda(cual));
				if (cual.equals("reinicio")) {
					fondo.append(banda(cual)); // Dos veces: el rojo se ve hasta el final del texto.
				}
				m = fondo.append(m.withStyle(Style::withoutShadow));
			}
		} else if (c.getContents() instanceof TranslatableContents t && t.getKey().equals("calvoscraft.cara.obras")) {
			m = Component.empty().append(m.withStyle(Style::withoutShadow));
		} else if (c.getContents() instanceof TranslatableContents t && t.getArgs().length > 0) {
			Object[] partes = Arrays.stream(t.getArgs()).map(a -> a instanceof Component x ? vestir(x) : a).toArray();
			if (t.getKey().startsWith("calvoscraft.chat.")) {
				// La segunda y la tercera son los nombres.
				for (int i = 1; i <= 2; i++) {
					partes[i] = Component.empty().withStyle(s -> s.withFont(GRUESA)).append((Component) partes[i]);
				}
			}
			m = MutableComponent.create(new TranslatableContents(t.getKey(), t.getFallback(), partes));
		}
		Style s = c.getStyle();
		if (s.isBold()) {
			// Con la negrita de siempre, el juego dibuja cada letra dos veces y se emborrona.
			s = s.withBold(null).withFont(GRUESA);
		}
		if (COMUN.equals(s.getColor())) {
			s = s.withColor(color(c.getString())).withFont(GRUESA);
		} else if (s.getColor() != null) {
			s = s.withColor(TONOS.getOrDefault(s.getColor(), s.getColor()));
		}
		if (c.getContents() instanceof TranslatableContents t && t.getKey().startsWith("calvoscraft.titulo.")) {
			s = s.withoutShadow();
		}
		m.setStyle(s);
		for (Component h : c.getSiblings()) {
			m.append(vestir(h));
		}
		return m;
	}
}
