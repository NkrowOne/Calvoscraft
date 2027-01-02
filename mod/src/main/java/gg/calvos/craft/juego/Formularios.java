package gg.calvos.craft.juego;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import eu.pb4.polymer.core.api.item.PolymerItemUtils;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Precio;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.CustomAll;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Los menús de quien juega en Bedrock: listas de botones grandes, hechas para tocar con el dedo. Los de Java son cofres
 * y ventanas pensados para el ratón, y en un móvil quedan diminutos.
 */
public final class Formularios {
	/** Quien los manda de verdad: lo pone la extensión de Geyser. Sin ella no hay nadie en Bedrock. */
	public interface Emisor {
		/** Contesta con el número del botón, o -1 si se cierra. @return si se ha podido mandar */
		boolean lista(UUID quien, String titulo, String texto, List<String[]> botones, IntConsumer alContestar);

		/** Contesta con lo escrito en cada casilla, o null si se cierra. @param escritos lo que trae escrito cada una al abrirse */
		boolean casillas(UUID quien, String titulo, String texto, List<String> nombres, List<String> escritos, Consumer<List<String>> alContestar);

		/** Un nombre del propio Minecraft en el idioma del jugador, o null. */
		String traducir(UUID quien, String clave);
	}

	/** Un botón: lo que se lee, la imagen (sin «textures/»; puede faltar) y lo que hace. */
	record Boton(String texto, String imagen, Runnable accion) {
		Boton {
			String dice = sinColor(texto);
			if (dice.startsWith("Buscar")) {
				imagen = "ui/magnifyingGlass";
			} else if (dice.startsWith("No, ")) {
				imagen = "ui/calvos/icono_volver"; // No hace nada: vuelve a la ventana de antes.
			} else if (dice.startsWith("Sí, ") && "ui/cancel".equals(imagen)) {
				imagen = "ui/icon_trash";
			} else if (imagen == null) {
				imagen = switch (dice) {
					case "Volver" -> "ui/calvos/icono_volver";
					case "Cerrar", "Cancelar", "Ahora no", "Más tarde" -> "ui/cancel";
					case "Anterior", "Más reciente" -> "items/book_normal";
					case "Añadir" -> "ui/color_plus";
					case String t when t.startsWith("Sí, ") -> "ui/confirm";
					default -> null;
				};
			}
		}
	}

	public static volatile Emisor emisor;

	/** Lo que cabe en cada línea de un botón, y cuántas caben debajo del nombre. */
	private static final int LARGO = 42, LINEAS = 2;
	/** Lo que queda suelto donde había un dibujo: el espacio del principio de la línea y el signo de interrogación que hacía de icono. */
	private static final Pattern SUELTO = Pattern.compile("(?m)^((?:§.)*)(?: +|\\?(?:§.)* +)+");
	private static final Pattern COLUMNAS = Pattern.compile("tabla=[^,;]*,[^,;]*(?:;|$)"), CABECERA = Pattern.compile("tabla=([^;]*[^;, ])(?:;|$)"), DOS_COLUMNAS = Pattern.compile("(?m)^(.*?)((?:§.)*) - ");
	private static final Pattern ICONO = Pattern.compile("[:;](icono|cara|imagen)=([^;]+)(?:;dibujo=([^;]+))?");
	private static final Pattern SIMBOLOS = Pattern.compile("([✔✖✕→←▶★♪⚔]) ?");
	private static final Pattern COLORES_DEL_PRINCIPIO = Pattern.compile("(?:§.)*");
	private static final Pattern HUECO = Pattern.compile("%(?:(\\d+)\\$)?[sd]|%%");
	/** El fondo de los menús es azul noche: los colores oscuros del chat no se leen encima. */
	private static final Map<Character, String> CLAROS = Map.of('0', "§f", '8', "§7", '1', "§9", '2', "§a", '3', "§b", '4', "§c", '5', "§d", '6', "§e");
	/** Los dieciséis del chat, en el orden de sus letras. */
	private static final int[] COLORES = {
		0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
	};
	/** El dibujo del botón según la orden que manda. */
	private static final Map<String, String> POR_ORDEN = new LinkedHashMap<>();
	/** Lo que sale en varios menús lleva en todos la misma figura: la de su cabecera. */
	private static final Map<String, String> POR_NOMBRE = new HashMap<>();
	private static final Map<String, String> POR_AVISO = Map.of("ivy", "ui/calvos/figura-ivy", "amigo", "ui/calvos/figura-amigos", "baul", "ui/calvos/figura-baul");
	private static final Map<String, String> IMAGENES = new HashMap<>();
	private static final Map<String, String> NOMBRES = new HashMap<>();
	/** El menú que tiene abierto cada uno: una respuesta a otro anterior ya no vale. */
	private static final Map<UUID, Object> ABIERTOS = new HashMap<>();
	/** Hasta qué tic no se atiende otro toque de cada uno: ver {@link #repetido}. */
	private static final Map<UUID, Integer> QUIETO = new HashMap<>();
	/** Lo último que ha tocado cada uno, mientras no cierre la ventana: ver {@link #conFoco}. */
	private static final Map<UUID, Tocado> TOCADOS = new HashMap<>();
	/** En tics: lo que puede tardar en verse una ventana, lo que se espera al cerrarla y lo que separa dos avisos de un mismo toque mantenido. */
	private static final int EN_CAMINO = 60, AL_CERRAR = 10, MANTENIDO = 8;
	/** Lo que puede tardar en volver la ventana de un juego después de tocarla, en tics. */
	private static final int SIGUE = 240;

	static {
		String[][] ordenes = {
			{"parcela permisos retirar", "ui/cancel"}, {"parcela permisos dar", "ui/color_plus"}, {"parcela permisos", "items/door_wood"}, {"amigos aceptar", "ui/confirm"}, {"amigos rechazar", "ui/cancel"}, {"amigos cancelar", "ui/cancel"}, {"amigos quitar", "ui/cancel"}, {"amigos añadir", "ui/color_plus"}, {"amigos mapa", "items/map_filled"}, {"amigos esconder", "items/map_filled"}, {"amigos ubicacion", "items/map_filled"}, {"amigos seguir", "items/compass_item"}, {"juegos invitar", "ui/calvos/figura-juegos"}, {"parcela ir", "ui/calvos/figura-parcela"}, {"parcela ver", "ui/calvos/figura-parcela"}, {"parcela dejar", "ui/icon_trash"}, {"parcela restaurar", "items/iron_shovel"},
			{"parcela", "ui/calvos/figura-parcela"}, {"inmobiliaria retirar", "ui/cancel"}, {"inmobiliaria", "ui/calvos/figura-venta"}, {"baul", "ui/calvos/figura-baul"}, {"mochila", "ui/calvos/figura-perfil"}, {"sastreria", "ui/calvos/figura-sastreria"}, {"bazar", "ui/calvos/figura-bazar"}, {"pasaporte", "ui/calvos/figura-pasaporte"}, {"rango", "ui/calvos/figura-titulos"}, {"rumor", "ui/calvos/figura-descubre"}, {"instrumentos cancion 0", "ui/calvos/figura-instrumentos"}, {"instrumentos cancion -1", "ui/calvos/icono_volver"}, {"instrumentos cancion", "ui/calvos/figura-musica"}, {"instrumentos", "ui/calvos/figura-instrumentos"}, {"comida", "ui/calvos/figura-comida"}, {"paquetes recoger", "blocks/chest_front"}, {"paquetes envios", "ui/calvos/figura-mapa-correo"}, {"paquetes", "ui/calvos/figura-paquetes"}, {"ciudad", "ui/calvos/figura-viaje"}, {"salvaje", "ui/calvos/figura-salvaje"}, {"mercado", "ui/calvos/figura-mercado"}, {"armeria", "ui/calvos/figura-armeria"}, {"arsenal", "ui/calvos/figura-arsenal"}, {"taller armas", "ui/calvos/figura-arsenal"}, {"taller feria", "ui/calvos/figura-bazar"}, {"taller", "ui/calvos/figura-taller"}, {"fiesta", "ui/calvos/figura-fiesta"},
			{"calvomatica premios", "ui/calvos/figura-coleccion"}, {"calvomatica auras", "ui/calvos/figura-auras"}, {"calvomatica aura", "ui/calvos/figura-auras"}, {"calvomatica ayuda", "ui/calvos/figura-ayuda"}, {"calvomatica", "ui/calvos/figura-calvomatica"},
			{"juegos titulo", "ui/calvos/figura-titulos"}, {"juegos salir", "ui/cancel"}, {"juegos guardia", "ui/calvos/juego_guardia"}, {"juegos", "ui/calvos/figura-juegos"},
			{"casino girar", "ui/calvos/icono_tirada"}, {"casino", "ui/calvos/figura-ruleta"}, {"monedas", "ui/calvos/figura-monedas"}, {"misiones", "ui/calvos/figura-vecinos"}, {"perfil coleccion", "ui/calvos/figura-coleccion"}, {"perfil progresos", "ui/calvos/figura-progresos"}, {"perfil", "ui/calvos/figura-perfil"}, {"sethome", "ui/calvos/figura-cama"}, {"home", "ui/calvos/figura-cama"}, {"menu", "ui/calvos/figura-ivy"}, {"ivy", "ui/calvos/figura-ivy"}, {"creativo", "items/diamond_pickaxe"}, {"admin", "ui/op"},
			{"skin quitar", "ui/refresh_light"}, {"skin", "ui/calvos/figura-skin"}, {"vincular separar", "ui/icon_trash"}, {"vincular", "ui/calvos/figura-cuentas"}, {"java", "ui/calvos/icono_corona"}, {"discord", "ui/calvos/figura-discord"}
		};
		for (String[] o : ordenes) {
			POR_ORDEN.put(o[0], o[1]);
		}
		String[][] nombres = {
			{"ivy", "Pregunta a Ivy", "Conocer a Ivy"}, {"novedades", "Novedades"}, {"parcela", "Mis parcelas", "Parcelas", "Reclamar mi parcela", "Ir a la parcela"}, {"monedas", "Ganar monedas", "Conseguir monedas", "Mis monedas", "Monedas"},
			{"descubre", "Descubre lugares", "Lugares de la ciudad"}, {"poste", "Ir a la plaza", "Volver a la ciudad", "Ir a la ciudad"}, {"cama", "Volver a casa"}, {"tumba", "Mi tumba"}, {"viaje", "Ir con alguien", "Ir a su lado"},
			{"escudo", "Administración", "Administradores"}, {"clasificacion", "Clasificación", "Combates"}, {"campana", "Eventos", "Elegir avisos", "Anunciar"}, {"juegos", "Juegos"}, {"busca", "Se busca"}, {"venta", "Inmobiliaria", "Poner en venta", "Gestionar la venta", "Ver la oferta"},
			{"concurso", "Concurso"}, {"amigos", "Amigos"}, {"perfil", "Mi perfil"}, {"vecinos", "Misiones"}, {"registro", "Registro"}, {"servidor", "Servidor", "Estado"}, {"mazo", "Destrozos", "Sanciones"}, {"candado", "Bloqueados", "Contraseña nueva"},
			{"libro", "Guía"}, {"musica", "Canciones", "Mis canciones"}, {"baul", "Abrir el baúl"}, {"salvaje", "Explorar", "Explorar el mundo"}, {"arsenal", "Armas especiales"}, {"cuentas", "Java y Bedrock"}
		};
		for (String[] n : nombres) {
			for (int k = 1; k < n.length; k++) {
				POR_NOMBRE.put(n[k], n[0]);
			}
		}
		for (String juego : List.of("calva", "menu", "patata", "dice", "brocha", "esbirros", "guardia")) {
			for (String orden : List.of("votar", "reglas", "solo")) {
				POR_ORDEN.put("juegos " + orden + " " + juego, "ui/calvos/juego_" + juego);
			}
		}
		leer("/calvoscraft/iconos_bedrock.json", IMAGENES);
		leer("/calvoscraft/iconos_gorros.json", IMAGENES);
		leer("/calvoscraft/iconos_muebles.json", IMAGENES);
		leer("/calvoscraft/iconos_auras.json", IMAGENES);
		leer("/calvoscraft/iconos_titulos.json", IMAGENES);
		leer("/calvoscraft/iconos_obras.json", IMAGENES);
		for (String disco : List.of("cat", "blocks", "otherside", "far", "mall", "chirp")) {
			IMAGENES.put("music_disc_" + disco, "items/record_" + disco);
		}
		IMAGENES.put("player_head", "ui/icon_steve");
		for (String copa : List.of("atardecer", "marea", "menta", "rubi")) {
			IMAGENES.put("calvoscraft:fiesta/copa_" + copa, "ui/calvos/copa-" + copa);
		}
		for (String cosa : List.of("cana", "vino", "sidra", "ron", "whisky", "orujo", "aceitunas", "bravas", "croquetas", "tortilla", "agua")) {
			IMAGENES.put("calvoscraft:barra/" + cosa, "ui/calvos/barra-" + cosa);
		}
		for (String plano : List.of("cartel_vinilo", "flecha_arriba", "flecha_der", "flecha_abajo")) {
			IMAGENES.put("calvoscraft:fiesta/" + plano, "ui/calvos/fiesta-" + plano.replace('_', '-'));
		}
		IMAGENES.put("calvoscraft:fiesta/bola", IMAGENES.get("calvoscraft:arma/bola_disco"));
		// El cristal que flota en cada poste, del color de su barrio.
		for (Inmobiliaria.Zona z : Inmobiliaria.Zona.values()) {
			IMAGENES.put("calvoscraft:cristal_" + z.clave, "ui/calvos/cristal_" + z.clave);
		}
		IMAGENES.put("calvoscraft:calvomatica/capsula_rojo", "ui/calvos/figura-calvomatica");
		IMAGENES.put("calvoscraft:premio_tirada", "ui/calvos/icono_tirada");
		IMAGENES.put("calvoscraft:premio_tragaperras", "ui/calvos/icono_tragaperras");
		IMAGENES.put("calvoscraft:premio_monedas", "ui/calvos/icono_monedas");
		// Las fichas y los cerdos del Casino: los dibuja herramientas/generar_menu_mesas.py.
		for (int ficha : MenuMesa.FICHAS) {
			IMAGENES.put("calvoscraft:ficha_" + ficha, "ui/calvos/ficha_" + ficha);
		}
		for (int c = 1; c <= CarreraCerdos.CERDOS.size(); c++) {
			IMAGENES.put("calvoscraft:cerdo_" + c, "ui/calvos/cerdo_" + c);
		}
		for (String mod : List.of("tsadecorations", "polydecorations", "casa", "farmersdelight", "polychess", "brewery", "dnt", "mns", "nullscape")) {
			leer("/resourcepacks/servidor/data/" + mod + "/lang/es_es.json", NOMBRES);
		}
	}

	private Formularios() {
	}

	private static void leer(String archivo, Map<String, String> donde) {
		try (InputStream e = Formularios.class.getResourceAsStream(archivo)) {
			if (e != null) {
				JsonObject o = JsonParser.parseReader(new InputStreamReader(e, StandardCharsets.UTF_8)).getAsJsonObject();
				o.entrySet().forEach(x -> donde.put(x.getKey(), x.getValue().getAsString()));
			}
		} catch (IOException e) {
			CalvosCraft.LOG.warn("No se puede leer {}", archivo, e);
		}
	}

	/** Si a este jugador se le habla con formularios. */
	static boolean usa(ServerPlayer j) {
		return emisor != null && Bedrock.es(j);
	}

	/** Si tiene un menú delante, sea del tipo que sea. */
	public static boolean ocupado(ServerPlayer j) {
		return j.containerMenu != j.inventoryMenu || ABIERTOS.containsKey(j.getUUID());
	}

	public static void salir(UUID id) {
		ABIERTOS.remove(id);
		QUIETO.remove(id);
		TOCADOS.remove(id);
	}

	/**
	 * Si ese toque sobra. Bedrock repite el aviso mientras no suelta la pantalla o el botón, y la ventana tarda en salir: con cada uno, Geyser la cerraría y abriría otra igual.
	 * Con una delante no se puede tocar nada: si pasa un rato y sigue tocando, es que no le ha llegado, y se atiende.
	 */
	static boolean repetido(ServerPlayer j) {
		int ahora = CalvosCraft.servidor().getTickCount(), hasta = QUIETO.getOrDefault(j.getUUID(), ahora);
		if (!usa(j) || ahora >= hasta) {
			return false;
		}
		QUIETO.put(j.getUUID(), Math.max(hasta, ahora + MANTENIDO));
		return true;
	}

	/** Le deja una ventana delante. @return la marca para reconocer su respuesta */
	private static Object abierto(UUID id) {
		Object este = new Object();
		ABIERTOS.put(id, este);
		QUIETO.put(id, CalvosCraft.servidor().getTickCount() + EN_CAMINO);
		return este;
	}

	// ---- Los textos ----

	/** Lo que no se ve en Bedrock: los dibujos que van dentro de una letra propia. */
	private static String limpio(String t) {
		StringBuilder s = new StringBuilder();
		t.codePoints().filter(c -> !(c >= 0xE000 && c <= 0xF8FF) && c < 0xF0000).forEach(s::appendCodePoint);
		return s.toString();
	}

	private static String nombre(UUID quien, String clave, String sino) {
		String s = NOMBRES.get(clave);
		if (s == null && emisor != null && quien != null) {
			s = emisor.traducir(quien, clave);
		}
		if (s == null) {
			s = Recetas.deMinecraft(clave);
		}
		return s != null ? s : Language.getInstance().getOrDefault(clave, sino != null ? sino : clave);
	}

	private static String letra(TextColor color) {
		int c = color.getValue(), mejor = Integer.MAX_VALUE;
		char l = 'f';
		for (int i = 0; i < COLORES.length; i++) {
			int v = COLORES[i], r = (c >> 16 & 255) - (v >> 16 & 255), g = (c >> 8 & 255) - (v >> 8 & 255), b = (c & 255) - (v & 255), d = r * r + g * g + b * b;
			if (d < mejor) {
				mejor = d;
				l = Character.forDigit(i, 16);
			}
		}
		return String.valueOf(l);
	}

	/** Con un solo símbolo que no tenga su letra, Bedrock cambia la de todo el texto: se ponen los dibujos del paquete o algo que sí tenga. */
	private static String conSimbolos(UUID quien, String t, String codigo) {
		return quien == null ? t : SIMBOLOS.matcher(t).replaceAll(m -> Matcher.quoteReplacement(switch (m.group(1)) {
			case "✔" -> dibujado(quien, "hecho", codigo);
			case "✖", "✕" -> dibujado(quien, "error", codigo);
			case "→", "▶" -> "» ";
			case "←" -> "« ";
			default -> "";
		}));
	}

	private static String dibujado(UUID quien, String icono, String codigo) {
		String s = nombre(quien, "calvoscraft.icono." + icono, "");
		return s.isEmpty() ? "" : "§f" + s + codigo;
	}

	private static void escribir(UUID quien, Component c, Style de, boolean boton, StringBuilder s) {
		Style e = c.getStyle().applyTo(de);
		StringBuilder codigo = new StringBuilder("§r");
		if (e.getColor() != null) {
			String l = letra(e.getColor());
			codigo.append(CLAROS.getOrDefault(l.charAt(0), "§" + l));
		}
		// En un botón, el nombre ya destaca por el color: en negrita, la letra de Bedrock se emborrona.
		if (e.isBold() && !boton) {
			codigo.append("§l");
		}
		switch (c.getContents()) {
			case PlainTextContents t -> {
				String limpio = limpio(t.text());
				if (!limpio.isEmpty()) {
					s.append(codigo).append(conSimbolos(quien, limpio, codigo.toString()));
				}
			}
			case TranslatableContents t when t.getKey().equals(Precio.CLAVE) -> {
				String moneda = quien == null ? "" : nombre(quien, "calvoscraft.moneda", ""), cuantas = ((Component) t.getArgs()[0]).getString();
				s.append(moneda.isEmpty() ? codigo + t.getFallback().replace("%s", cuantas) : "§f" + moneda + codigo + cuantas);
			}
			case TranslatableContents t -> s.append(codigo).append(rellenar(quien, nombre(quien, t.getKey(), t.getFallback()), t.getArgs()));
			default -> {
			}
		}
		c.getSiblings().forEach(h -> escribir(quien, h, e, boton, s));
	}

	/** Sin colores ni dibujos, para sacarlo del juego: el servidor solo trae sus propios nombres en inglés. */
	static String enEspanol(Component c) {
		return sinColor(texto(null, c, false)).strip();
	}

	private static String rellenar(UUID quien, String texto, Object[] datos) {
		int[] sigue = {0};
		return HUECO.matcher(texto).replaceAll(m -> {
			if (m.group().equals("%%")) {
				return "%";
			}
			int i = m.group(1) != null ? Integer.parseInt(m.group(1)) - 1 : sigue[0]++;
			Object o = i < datos.length ? datos[i] : "";
			return Matcher.quoteReplacement(o instanceof Component c ? sinColor(texto(quien, c, false)) : String.valueOf(o));
		});
	}

	private static String texto(UUID quien, Component c, boolean boton) {
		StringBuilder s = new StringBuilder();
		escribir(quien, Bedrock.tactil(c), Style.EMPTY, boton, s);
		// El punto medio sale en Bedrock como una raya descolocada, y con el redondo o los suspensivos en una sola letra el juego cambia la del texto entero.
		return SUELTO.matcher(s.toString().strip()).replaceAll("$1").replace(" · ", " - ").replace('•', '-').replace("…", "...");
	}

	static String texto(UUID quien, Component c) {
		return texto(quien, c, false);
	}

	static String texto(ServerPlayer j, Component c) {
		return texto(j.getUUID(), c, false);
	}

	static String sinColor(String t) {
		return t.replaceAll("§.", "");
	}

	private static String titulo(ServerPlayer j, Component c) {
		// La barra del título ya destaca por sí sola.
		return sinColor(texto(j, c));
	}

	/** Los nombres van en blanco, como en Java, menos lo que borra, en rojo. En los objetos guardan también su color lo que está listo, en verde, y el nivel de cada pieza. */
	private static String enBlanco(String t, boolean objeto) {
		Matcher m = COLORES_DEL_PRINCIPIO.matcher(t);
		m.lookingAt();
		String antes = m.group();
		int color = -1;
		for (int i = 1; i < antes.length(); i += 2) {
			color = "0123456789abcdef".indexOf(antes.charAt(i)) >= 0 ? antes.charAt(i) : antes.charAt(i) == 'r' ? -1 : color;
		}
		boolean guarda = color == 'c' || objeto && (color == 'a' || color == '7' || color > 0 && color != 'e' && !antes.contains("§l"));
		return (guarda ? "§" + (char) color : "§f") + t.substring(antes.length()).replace("§l", "");
	}

	/** El nombre arriba y lo que quepa de la explicación debajo. */
	private static String rotulo(ServerPlayer j, Component nombre, int cuantos, List<Component> notas, boolean objeto) {
		UUID id = j.getUUID();
		StringBuilder s = new StringBuilder(enBlanco(texto(id, nombre, true), objeto));
		if (cuantos > 1) {
			s.append(" §r×").append(cuantos);
		}
		int linea = 0, largo = 0;
		for (String t : notas.stream().flatMap(n -> texto(id, n, true).lines()).toList()) {
			int mide = sinColor(t).length();
			if (mide == 0) {
				continue;
			}
			if (linea > 0 && largo + 3 + mide <= LARGO) {
				s.append("§r§7 - ").append(t);
				largo += 3 + mide;
			} else if (linea + lineas(t) <= LINEAS) {
				s.append("\n").append(t);
				linea += lineas(t);
				largo = lineas(t) > 1 ? LARGO : mide;
			} else if (linea == 0) {
				// No cabe entera: se queda en la última palabra que quepa.
				s.append("\n").append(recortar(t, LARGO * LINEAS - 4)).append("...");
				break;
			} else {
				break;
			}
		}
		// El gris lo pone el menú, algo azulado: es el color de lo que no lleva otro.
		return s.toString().replace("§7", "§r");
	}

	/** Las líneas que ocupa al partirse por palabras. */
	private static int lineas(String t) {
		int n = 1, lleva = 0;
		for (String p : sinColor(t).split(" ")) {
			if (lleva > 0 && lleva + 1 + p.length() > LARGO) {
				n++;
				lleva = 0;
			}
			lleva += (lleva > 0 ? 1 : 0) + p.length();
		}
		return n;
	}

	private static String recortar(String t, int cuanto) {
		int i = 0, visto = 0, corte = 0;
		while (i < t.length() && visto <= cuanto) {
			if (t.charAt(i) == '§') {
				i += 2;
				continue;
			}
			if (t.charAt(i) == ' ') {
				corte = i;
			}
			visto++;
			i++;
		}
		return t.substring(0, corte > 0 ? corte : i);
	}

	// ---- De los menús de cofre ----

	private static Component nombre(ItemStack i) {
		return i.getHoverName();
	}

	private static List<Component> notas(ItemStack i) {
		List<Component> l = i.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines();
		ItemEnchantments e = i.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
		boolean lleva = !e.isEmpty() && i.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).shows(DataComponents.ENCHANTMENTS);
		if (!lleva && !i.isDamaged()) {
			return l;
		}
		// Lo que Java enseña al pasar por encima.
		l = new ArrayList<>(l);
		if (lleva) {
			MutableComponent todos = Component.empty();
			e.entrySet().forEach(x -> todos.append(todos.getSiblings().isEmpty() ? "" : ", ").append(Enchantment.getFullname(x.getKey(), x.getIntValue())));
			String primero = Enchantment.getFullname(e.entrySet().iterator().next().getKey(), e.entrySet().iterator().next().getIntValue()).getString();
			if (l.stream().noneMatch(x -> x.getString().contains(primero))) {
				l.addFirst(todos);
			}
		}
		if (i.isDamaged() && l.stream().noneMatch(x -> x.getString().contains(" de " + Texto.numero(i.getMaxDamage())))) {
			l.add(Component.literal("Le queda el " + Math.max(1, 100 - 100 * i.getDamageValue() / i.getMaxDamage()) + " %"));
		}
		return l;
	}

	/** Le pone al icono de un botón el dibujo de esa pieza, si lo tiene. Solo para los menús táctiles. */
	static ItemStack dibujo(ItemStack i, String clave) {
		Identifier modelo = Identifier.fromNamespaceAndPath(CalvosCraft.ID, clave);
		if (IMAGENES.containsKey(modelo.toString())) {
			i.set(DataComponents.ITEM_MODEL, modelo);
		}
		return i;
	}

	/** El dibujo de un icono con el nombre que se le da en las ventanas. */
	static String imagen(String icono) {
		return IMAGENES.get(icono);
	}

	static String imagen(ItemStack i) {
		if (Mochila.es(i)) {
			return IMAGENES.get(Mochila.enBedrock(i).toString());
		}
		Identifier id = BuiltInRegistries.ITEM.getKey(i.getItem()), modelo = i.get(DataComponents.ITEM_MODEL);
		if (modelo != null && modelo.getNamespace().equals(CalvosCraft.ID)) {
			// Los gorros: los dibuja herramientas/generar_bedrock.py.
			String propia = IMAGENES.get(modelo.toString());
			if (propia != null) {
				return propia;
			}
		}
		String pocion = pocion(i);
		return pocion != null ? pocion : IMAGENES.get(id.getNamespace().equals("minecraft") ? id.getPath() : id.toString());
	}

	/** Bedrock tiene un frasco de cada color, con el nombre de su efecto. */
	private static final Map<String, String> FRASCOS = Map.ofEntries(
		Map.entry("swiftness", "moveSpeed"), Map.entry("slowness", "moveSlowdown"), Map.entry("strength", "damageBoost"), Map.entry("healing", "heal"), Map.entry("harming", "harm"), Map.entry("leaping", "jump"),
		Map.entry("regeneration", "regeneration"), Map.entry("fire_resistance", "fireResistance"), Map.entry("water_breathing", "waterBreathing"), Map.entry("invisibility", "invisibility"), Map.entry("night_vision", "nightVision"),
		Map.entry("weakness", "weakness"), Map.entry("poison", "poison"), Map.entry("turtle_master", "turtleMaster"), Map.entry("slow_falling", "slowFall"), Map.entry("wind_charged", "windCharged"), Map.entry("weaving", "weaving"),
		Map.entry("oozing", "oozing"), Map.entry("infested", "infested")
	);

	private static String pocion(ItemStack i) {
		String forma = i.is(Items.POTION) ? "" : i.is(Items.SPLASH_POTION) ? "splash_" : i.is(Items.LINGERING_POTION) ? "lingering_" : null;
		var lleva = forma == null ? null : i.get(DataComponents.POTION_CONTENTS);
		String cual = lleva == null ? null : lleva.potion().flatMap(p -> p.unwrapKey()).map(k -> FRASCOS.get(k.identifier().getPath().replaceFirst("^(long|strong)_", ""))).orElse(null);
		return cual == null ? null : "items/potion_bottle_" + forma + cual;
	}

	static String imagen(ServerPlayer j, ItemStack i) {
		String imagen = imagen(i);
		// Si es de un mod y no tiene dibujo propio, el del objeto normal con el que se ve en la mano.
		return imagen != null || i.isEmpty() ? imagen : imagen(PolymerItemUtils.getPolymerItemStack(i, j.connection.getPacketContext(), j.registryAccess()));
	}

	static Boton boton(ServerPlayer j, ItemStack i, String imagen, Runnable accion) {
		return new Boton(rotulo(j, nombre(i), i.getCount(), notas(i), true), imagen != null ? imagen : imagen(j, i), accion);
	}

	/** Lo que en Java es un objeto que solo se mira. Si su nombre no tiene color, va en amarillo para que se distinga de la explicación. */
	static String parrafo(ServerPlayer j, ItemStack i) {
		String titulo = texto(j, nombre(i));
		StringBuilder s = new StringBuilder(notas(i).isEmpty() || !titulo.replace("§r", "").equals(sinColor(titulo)) ? titulo : "§e" + sinColor(titulo));
		if (i.getCount() > 1) {
			s.append(" ×").append(i.getCount());
		}
		notas(i).forEach(n -> s.append("\n").append(texto(j, n)));
		return s.toString();
	}

	// ---- Mandarlos ----

	/** @param vale si al contestar sigue teniendo sentido: puede haberse ido lejos con el menú abierto */
	static void lista(ServerPlayer j, Component titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		lista(j, null, titulo, texto, botones, vale, alCerrar);
	}

	/** @param figura la de la cabecera, como en {@link Titulos}, o null si se sabe por el título */
	static void lista(ServerPlayer j, String figura, Component titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		lista(j, figura, null, titulo, texto, botones, vale, alCerrar);
	}

	/** @param retrato el dibujo de lo que se trata, para enseñarlo en grande, o null */
	static void lista(ServerPlayer j, String figura, String retrato, Component titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		if (retrato == null && Aspecto.caben(botones)) {
			Aspecto.fichas(j, figura, titulo(j, titulo), texto, botones, vale, alCerrar);
		} else {
			Aspecto.lista(j, figura, retrato, titulo(j, titulo), texto, botones, vale, alCerrar);
		}
	}

	/** La que se está enviando, si ya se sabe cuál es ({@link Camino}); si no, es una suelta. */
	private static Camino.Paso suya;

	/** Lo que se envíe mientras tanto es esa ventana. */
	static void de(Camino.Paso paso, Runnable enviar) {
		Camino.Paso antes = suya;
		suya = paso;
		try {
			enviar.run();
		} finally {
			suya = antes;
		}
	}

	/** @param ventana su título, sin las cifras, que cambian de una vez a otra */
	private record Tocado(int cual, String ventana, String texto, int tic) {
	}

	private static String sinCifras(String t) {
		return t.replaceAll("§.|[\\d\\s|.,]", "");
	}

	/** El primer renglón de un botón, sin su papel: lo de debajo puede haber cambiado al tocarlo, como en un ajuste que se enciende y se apaga. */
	private static String nombre(Boton b) {
		String t = sinCifras(b.texto.lines().findFirst().orElse(""));
		return t.isEmpty() ? t : t.substring(1);
	}

	/**
	 * Cada toque trae una ventana nueva. Si el ratón sigue quieto, o si se juega con un mando, Bedrock da el siguiente toque al primer botón de esa ventana, esté donde esté:
	 * quien pulsaba dos veces en el mismo sitio, para comprar y confirmar, acababa en la primera pestaña. Se marca el que ocupa el lugar del que se acaba de tocar.
	 */
	private static List<Boton> conFoco(UUID id, String titulo, List<Boton> botones) {
		Tocado t = TOCADOS.get(id);
		if (t == null || CalvosCraft.servidor().getTickCount() - t.tic > SIGUE || !t.ventana.equals(sinCifras(titulo))) {
			return botones;
		}
		int n = Aspecto.mismoSitio(titulo, t.cual);
		Boton b = n < botones.size() ? Aspecto.conFoco(titulo, n, botones.get(n), t.texto.equals(nombre(botones.get(n)))) : null;
		if (b == null) {
			return botones;
		}
		List<Boton> l = new ArrayList<>(botones);
		l.set(n, b);
		return l;
	}

	/** Con el título ya escrito, y en él cómo hay que dibujarla: ver {@link Aspecto}. */
	static void lista(ServerPlayer j, String titulo, String texto, List<Boton> botones, BooleanSupplier vale, Runnable alCerrar) {
		Camino.Paso paso = suya != null ? suya : Camino.ventana(j, titulo, q -> lista(q, titulo, texto, botones, vale, alCerrar));
		UUID id = j.getUUID();
		Object este = abierto(id);
		List<String[]> l = conFoco(id, titulo, botones).stream().map(b -> new String[] {b.texto, b.imagen == null ? null : "textures/" + b.imagen}).toList();
		IntConsumer alContestar = n -> contestado(id, este, paso, q -> {
			if (n >= 0 && n < botones.size() && vale.getAsBoolean()) {
				TOCADOS.put(id, new Tocado(n, sinCifras(titulo), nombre(botones.get(n)), CalvosCraft.servidor().getTickCount()));
				botones.get(n).accion.run();
			} else if (n < 0) {
				TOCADOS.remove(id);
				alCerrar.run();
			}
		});
		if (!emisor.lista(id, titulo, texto, l, alContestar)) {
			ABIERTOS.remove(id, este);
		}
	}

	/** La respuesta llega por el hilo de Geyser: se atiende en el del juego. */
	private static void contestado(UUID id, Object cual, Camino.Paso paso, Consumer<ServerPlayer> accion) {
		var servidor = CalvosCraft.servidor();
		servidor.execute(() -> {
			ServerPlayer j = servidor.getPlayerList().getPlayer(id);
			if (ABIERTOS.remove(id, cual) && j != null) {
				QUIETO.put(id, servidor.getTickCount() + AL_CERRAR);
				Camino.en(j, paso, () -> accion.accept(j));
			}
		});
	}

	// ---- De las ventanas ----

	/** La misma ventana de {@link Ventanas#abrir}, con sus mismos botones y órdenes. */
	static void ventana(ServerPlayer j, Camino.Paso paso, Component titulo, boolean cerrable, List<DialogBody> cuerpo, List<Input> campos, List<ActionButton> botones, ActionButton salida) {
		StringBuilder s = new StringBuilder();
		for (DialogBody c : cuerpo) {
			String parte = switch (c) {
				case PlainMessage m -> tabla(m.contents(), texto(j, m.contents()));
				case ItemBody i -> i.description().map(d -> texto(j, d.contents())).orElse("");
				default -> "";
			};
			if (!sinColor(parte).isBlank()) {
				s.append(s.isEmpty() ? "" : "\n\n").append(parte);
			}
		}
		Runnable otraVez = cerrable ? () -> {
		} : () -> ventana(j, paso, titulo, false, cuerpo, campos, botones, salida);
		List<ActionButton> todos = new ArrayList<>(botones);
		// «Cerrar» sobra: Bedrock ya pone su aspa. «Volver» sí lleva a algún sitio.
		if (salida != null && salida.action().isPresent()) {
			todos.add(salida);
		}
		todos.removeIf(b -> sinColor(texto(j, b.button().label())).isBlank() || direccion(b).equals(CalvosEnlaces.MODPACK));
		List<ActionButton> escriben = campos.isEmpty() ? List.of() : todos.stream().filter(Formularios::escribe).toList();
		if (todos.size() == 1 && escriben.size() == 1) {
			// Aquí Bedrock no deja poner más botones: el aspa es su única salida, y lleva a la ventana de la que se viene.
			rellenar(j, paso, titulo, titulo, s.toString(), campos, escriben.getFirst(), cerrable ? () -> Camino.volver(j, paso) : otraVez);
			return;
		}
		List<Boton> l = new ArrayList<>();
		for (ActionButton b : todos) {
			l.add(new Boton(
				(Ventanas.avisa(b) ? "§c§l! §r" : "") + rotulo(j, b.button().label(), 1, b.button().tooltip().map(List::of).orElse(List.of()), false), dibujo(b),
				escriben.contains(b) ? () -> rellenar(j, paso, titulo, SIN_DECIR.contains(b.button().label().getString()) ? titulo : b.button().label(), s.toString(), campos, b, () -> ventana(j, paso, titulo, cerrable, cuerpo, campos, botones, salida)) : () -> hacer(j, b, Map.of())
			));
		}
		de(paso, () -> lista(j, titulo, s + "\n", l, () -> true, otraVez));
	}

	/** En las tablas de dos columnas, el valor va detrás de dos puntos: «Tres diamantes: 1000». En las demás, la primera línea dice qué es cada cosa. */
	private static String tabla(Component c, String t) {
		String marca = c.getStyle().getInsertion();
		Matcher m = COLUMNAS.matcher(marca != null ? marca : "");
		if (m.find()) {
			return DOS_COLUMNAS.matcher(t).replaceAll("$1§r:$2 ");
		}
		Matcher k = CABECERA.matcher(marca != null ? marca : "");
		// Si cada celda ya dice lo que es, la cabecera sobra.
		return k.find() && !t.contains(k.group(1).replaceAll("^.*, *|:\\d+", "")) ? "§7" + k.group(1).replaceAll(":\\d+", "").replaceAll(", *", " - ") + "\n" + t : t;
	}

	/** Lo que dice un botón de escribir cuando no dice qué se escribe: entonces su ventana lleva el nombre de aquella de la que sale. */
	private static final Set<String> SIN_DECIR = Set.of("Buscar", "Enviar", "Continuar", "Guardar", "Aceptar", "Preguntar", "Cambiar", "Añadir");

	/** @param de el título de la ventana de la que sale */
	private static void rellenar(ServerPlayer j, Camino.Paso paso, Component de, Component titulo, String texto, List<Input> campos, ActionButton b, Runnable alCerrar) {
		UUID id = j.getUUID();
		Object este = abierto(id);
		List<String> nombres = campos.stream().map(c -> c.control() instanceof TextInput t ? texto(j, t.label()) + (String.valueOf(t.label().getStyle().getInsertion()).contains("secreta") ? "\n§7Bedrock no oculta lo que escribes: comprueba que nadie mira tu pantalla." : "") : c.key()).toList();
		Consumer<List<String>> alContestar = escrito -> contestado(id, este, paso, q -> {
			if (escrito == null) {
				alCerrar.run();
				return;
			}
			Map<String, Action.ValueGetter> valores = new HashMap<>();
			for (int i = 0; i < campos.size(); i++) {
				String s = escrito.get(i);
				valores.put(campos.get(i).key(), Action.ValueGetter.of(campos.get(i).control() instanceof TextInput t && s.length() > t.maxLength() ? s.substring(0, t.maxLength()) : s));
			}
			hacer(q, b, valores);
		});
		if (!emisor.casillas(id, Aspecto.campos(j, titulo(j, de), titulo(j, titulo)), texto, nombres, campos.stream().map(c -> c.control() instanceof TextInput t ? t.initial() : "").toList(), alContestar)) {
			ABIERTOS.remove(id, este);
		}
	}

	private static boolean escribe(ActionButton b) {
		return b.action().isPresent() && !(b.action().get() instanceof StaticAction);
	}

	private static String direccion(ActionButton b) {
		return b.action().orElse(null) instanceof StaticAction a && a.value() instanceof ClickEvent.OpenUrl u ? u.uri().toString() : "";
	}

	/**
	 * El mismo que en Java (ver Dibujo): el del menú o el lugar al que lleva; si no, el que tenga esa orden, y si no, el objeto del botón.
	 * La marca la pone Ventanas: «cc:icono=bell;dibujo=poste», «cc:cara=Nombre» o «cc:imagen=discord».
	 */
	private static String dibujo(ActionButton b) {
		String marca = b.button().label().getStyle().getInsertion();
		Matcher m = ICONO.matcher(marca != null ? marca : "");
		boolean hay = m.find();
		if (hay && m.group(3) != null) {
			return "ui/calvos/boton/" + m.group(3);
		}
		String propio = porOrden(b);
		if (propio != null && POR_ORDEN.get(orden(b)) == propio) {
			return propio;
		}
		if (direccion(b).equals(CalvosEnlaces.DISCORD)) {
			return "ui/calvos/icono_discord";
		}
		String figura = POR_NOMBRE.get(sinColor(b.button().label().getString()));
		if (figura != null) {
			return "ui/calvos/figura-" + figura;
		}
		String deJava = !hay ? null : m.group(2).equals("purple_shulker_box") ? "ui/calvos/figura-baul" : m.group(1).equals("cara") ? "ui/icon_steve" : m.group(1).equals("imagen") ? "ui/calvos/icono_" + m.group(2) : IMAGENES.get(m.group(2));
		return deJava != null ? deJava : propio;
	}

	private static String porOrden(ActionButton b) {
		if (b.action().orElse(null) instanceof CustomAll a) {
			return POR_AVISO.get(a.id().getPath());
		}
		String orden = orden(b);
		return orden == null ? null : POR_ORDEN.containsKey(orden) ? POR_ORDEN.get(orden) : POR_ORDEN.entrySet().stream().filter(o -> orden.startsWith(o.getKey() + " ")).map(Map.Entry::getValue).findFirst().orElse(null);
	}

	/** La orden que manda, sin la barra. Ninguna en «Volver», que ya tiene su flecha. */
	private static String orden(ActionButton b) {
		String escrita = switch (b.action().orElse(null)) {
			case StaticAction a when a.value() instanceof ClickEvent.RunCommand c -> c.command();
			case CommandTemplate t -> t.template().instantiate(Map.of());
			case null, default -> null;
		};
		return escrita == null || b.button().label().getString().equals("Volver") ? null : escrita.startsWith("/") ? escrita.substring(1) : escrita;
	}

	/** Desde un formulario no se puede abrir el navegador: se dice qué hay que escribir en él. */
	private static void enlace(ServerPlayer j, Component titulo, String web) {
		Camino.Paso paso = Camino.ventana(j, titulo.getString(), q -> enlace(q, titulo, web));
		Boton sale = new Boton(paso.vuelve() ? "Volver" : "Cerrar", null, () -> Camino.volver(j, paso));
		de(paso, () -> lista(j, titulo, "§fEscribe esta dirección en tu navegador:\n\n§l" + web + "\n", List.of(sale), () -> true, () -> {
		}));
	}

	/** Lo mismo que haría Minecraft al pulsarlo. */
	static void hacer(ServerPlayer j, ActionButton b, Map<String, Action.ValueGetter> valores) {
		switch (b.action().flatMap(a -> a.createAction(valores)).orElse(null)) {
			case ClickEvent.RunCommand c -> Camino.ejecutar(j, c.command());
			case ClickEvent.Custom c -> Acceso.pulsar(j, c.id(), c.payload().orElse(null));
			case ClickEvent.OpenUrl u -> enlace(j, b.button().label(), u.uri().toString().replaceFirst("^https?://", ""));
			case null, default -> {
			}
		}
	}
}
