package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContextBuilder;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.SignedArgument;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lo que va detrás del nombre de un comando: se entiende «/casa crear choza» como «/casa guardar choza» y, si no hay forma de
 * entenderlo, se responde con una línea clara y un botón en vez del error de Minecraft. El nombre del comando, en {@link Ordenes}.
 */
public final class Escritura {
	/** Por comando, lo que se escribe por intuición y la parte que se quería decir. Vacía si sobra; con «/», otro comando. Sin tildes ni mayúsculas. */
	private static final Map<String, Map<String, String>> PARTES = new HashMap<>();
	/** Los argumentos de otros mods y de Minecraft, como se leen al escribir. */
	private static final Map<String, String> ARGUMENTOS = Map.ofEntries(
		Map.entry("name", "nombre"), Map.entry("player", "jugador"), Map.entry("players", "jugadores"), Map.entry("recipient", "jugador"), Map.entry("targets", "jugadores"),
		Map.entry("username", "jugador"), Map.entry("message", "mensaje"), Map.entry("reason", "motivo"), Map.entry("index", "número"), Map.entry("numero", "número"),
		Map.entry("amount", "cantidad"), Map.entry("count", "cantidad"), Map.entry("cuantas", "cantidad"), Map.entry("item", "objeto"), Map.entry("time", "tiempo"),
		Map.entry("duration", "duración"), Map.entry("value", "valor"), Map.entry("password", "contraseña"), Map.entry("group_id", "código"), Map.entry("group_name", "grupo"),
		Map.entry("cual", "aura"), Map.entry("codigo", "código"), Map.entry("cancion", "canción"), Map.entry("pagina", "página")
	);

	static {
		parte("casa", "guardar", "crear", "poner", "nueva", "nuevo", "anadir", "agregar", "hacer", "fijar", "establecer", "marcar", "set", "add", "create");
		parte("casa", "borrar", "eliminar", "quitar", "delete", "remove", "del");
		parte("casa", "renombrar", "rename", "nombre", "nombrar", "llamar");
		parte("casa", "lista", "listar", "list", "ver", "todas", "mias");
		parte("casa", "", "ir", "volver", "visitar", "tp");
		parte("amigos", "añadir", "crear", "poner", "nuevo", "nueva", "agregar", "invitar", "meter", "guardar", "add", "pedir", "solicitar", "solicitud");
		parte("amigos", "aceptar", "accept");
		parte("amigos", "llamar", "voz", "call", "llamada");
		parte("amigos", "rechazar", "deny", "decline");
		parte("amigos", "quitar", "eliminar", "borrar", "echar", "expulsar", "sacar", "delete", "remove");
		parte("amigos", "", "lista", "ver", "list");
		parte("amigos", "mapa", "minimapa", "ocultar", "ocultarme", "esconder", "mostrar", "mostrarme");
		parte("correo", "enviar", "mandar", "escribir", "crear", "poner", "nuevo", "nueva", "anadir", "send");
		parte("correo", "leer", "ver", "abrir", "read");
		parte("correo", "borrar", "eliminar", "quitar", "delete", "remove");
		parte("correo", "", "lista", "list");
		parte("parcela", "reclamar", "crear", "poner", "nueva", "nuevo", "comprar", "conseguir", "coger", "claim");
		parte("parcela", "dejar", "eliminar", "quitar", "borrar", "abandonar", "delete", "remove");
		parte("parcela", "restaurar", "vaciar", "limpiar", "reiniciar", "resetear", "reset", "clear");
		parte("parcela", "visitar", "tp");
		parte("parcela", "permisos dar", "anadir", "agregar", "invitar", "permitir", "add", "trust");
		parte("parcela", "permisos retirar", "expulsar", "echar", "untrust");
		parte("parcela", "permisos", "amigos", "permiso", "companeros");
		parte("parcela", "/inmobiliaria vender", "vender");
		parte("inmobiliaria", "vender", "crear", "poner", "nueva", "nuevo", "anadir", "publicar");
		parte("inmobiliaria", "retirar", "eliminar", "quitar", "borrar", "cancelar");
		parte("inmobiliaria", "ver", "visitar", "comprar");
		parte("mercado", "precio", "vender", "crear", "poner", "nuevo", "nueva", "anadir");
		parte("monedas", "/pagar", "enviar", "pagar", "dar", "mandar");
		parte("skin", "quitar", "eliminar", "borrar", "original", "recuperar");
		parte("skin", "", "poner", "crear", "nueva", "anadir", "cambiar", "usar");
		parte("musica", "subir", "crear", "poner", "nueva", "nuevo", "anadir", "agregar", "guardar", "add");
		parte("musica", "eliminar", "quitar", "delete", "remove");
		parte("musica", "mias", "lista", "ver", "list");
		parte("baul", "guardar", "poner", "meter", "anadir");
		parte("paquetes", "recoger", "abrir", "coger", "buzon", "recibidos", "sacar");
		parte("paquetes", "enviar", "mandar", "dejar", "poner", "nuevo", "crear", "a", "para");
		parte("paquetes", "envios", "enviados", "lista", "historial");
		parte("paquetes", "recuperar", "cancelar", "anular", "devolver");
		parte("juegos", "participar", "jugar", "entrar", "unirse", "apuntarse", "join");
		parte("juegos", "salir", "dejar", "abandonar", "quitar", "leave");
		parte("juegos", "votar", "voto", "elegir", "vota");
		parte("juegos", "/juegos reglas guardia", "guardias", "fortaleza", "oleadas");
		parte("noria", "subir", "montar", "entrar");
		parte("noria", "bajar", "salir");
		parte("calvomatica", "tirar", "jugar", "girar");
		parte("gestos", "parar", "quitar", "dejar", "salir");
		parte("discord", "vincular", "enlazar", "unir", "conectar", "link");
		parte("discord", "desvincular", "separar", "quitar", "eliminar", "unlink");
		parte("discord", "avisos", "notificaciones", "alertas");
		parte("vincular", "separar", "eliminar", "quitar", "borrar", "desvincular");
		parte("ignorar", "", "anadir", "poner", "a");
		parte("ir", "", "a", "con", "hasta");
		parte("traer", "", "a");
		parte("mensaje", "", "a", "para");
		parte("pagar", "", "a");
		parte("sebusca", "", "ver", "a");
		parte("perfil", "progresos", "logros", "progreso", "estadisticas", "stats");
		parte("perfil", "coleccion", "premios", "cosmeticos");
		parte("perfil", "encargos", "encargo", "semanal");
		parte("perfil", "semana", "encargos", "semanales");
		parte("voicechat", "invite", "invitar");
		parte("voicechat", "join", "entrar", "unirse");
		parte("voicechat", "leave", "salir", "dejar");
	}

	private Escritura() {
	}

	private static void parte(String raiz, String es, String... escritos) {
		for (String e : escritos) {
			PARTES.computeIfAbsent(raiz, r -> new HashMap<>()).put(e, es);
		}
	}

	/**
	 * @param escrito con el nombre del comando ya corregido. El espacio del final se quita: lo deja una ventana con un campo
	 *     sin rellenar, y con él Minecraft no entiende el comando; sin él, la ventana vuelve a salir
	 */
	public static String corregir(CommandDispatcher<CommandSourceStack> comandos, CommandSourceStack quien, String escrito) {
		String texto = escrito.stripTrailing();
		String[] p = texto.strip().split("\\s+", 3);
		CommandNode<CommandSourceStack> raiz = comandos.getRoot().getChild(p[0]);
		if (p.length == 1 || raiz == null || !Ordenes.visible(p[0])) {
			return texto;
		}
		CommandNode<CommandSourceStack> partes = raiz.getRedirect() != null ? raiz.getRedirect() : raiz;
		if (partes.getChildren().stream().noneMatch(h -> h.canUse(quien) && (h instanceof ArgumentCommandNode || Ordenes.sirve(quien, p[0], h.getName())))) {
			return p[0]; // «/ciudad ya»: no lleva nada detrás.
		}
		String resto = p.length > 2 ? " " + p[2] : "", llana = Ordenes.llana(p[1]);
		if (partes.getChild(p[1]) instanceof LiteralCommandNode<CommandSourceStack> l && l.canUse(quien) && Ordenes.sirve(quien, p[0], p[1])) {
			if (p[0].equals("casa") && p[1].equals("renombrar") && p.length > 2) {
				String[] n = p[2].split("\\s+", 2); // El nombre que tiene va en una palabra; el nuevo puede llevar espacios.
				String suya = suya(comandos, quien, lugar(n[0]));
				return "casa renombrar " + (suya == null ? lugar(n[0]) : suya) + (n.length > 1 ? " " + lugar(n[1]) : "");
			}
			if (p[0].equals("casa") && !resto.isEmpty()) {
				String suya = p[1].equals("borrar") ? suya(comandos, quien, lugar(p[2])) : null;
				return "casa " + p[1] + " " + (suya == null ? lugar(p[2]) : suya);
			}
			return texto;
		}
		if (p[0].equals("casa")) {
			String suya = suya(comandos, quien, lugar(p[1] + resto));
			if (suya != null) {
				return "casa " + suya; // Se puede llamar «nueva» a una casa.
			}
		}
		for (CommandNode<CommandSourceStack> h : partes.getChildren()) {
			if (h instanceof LiteralCommandNode && h.canUse(quien) && Ordenes.sirve(quien, p[0], h.getName()) && Ordenes.llana(h.getName()).equals(llana)) {
				return corregir(comandos, quien, p[0] + " " + h.getName() + resto);
			}
		}
		String es = PARTES.getOrDefault(p[0], Map.of()).get(llana);
		if (es != null && es.startsWith("/")) {
			return corregir(comandos, quien, es.substring(1) + resto);
		}
		if (es != null && es.isEmpty()) {
			// «/skin nueva» o «/ir a»: sin nada detrás, puede ser un nombre.
			return resto.isEmpty() && partes.getChildren().stream().anyMatch(h -> h instanceof ArgumentCommandNode) && !p[0].equals("casa") ? texto : corregir(comandos, quien, p[0] + resto);
		}
		if (es != null) {
			return p[0].equals("parcela") && es.equals("reclamar") && resto.isEmpty() ? "parcela libres" : corregir(comandos, quien, p[0] + " " + es + resto);
		}
		if (p[0].equals("pagar") && p.length > 2 && p[1].matches("\\d+")) {
			return "pagar " + p[2].replaceFirst("^a\\s+", "") + " " + p[1]; // «/pagar 100 a Ana»
		}
		return p[0].equals("casa") && cercana(quien, partes, p[0], p[1]) == null ? "casa " + lugar(p[1] + resto) : texto;
	}

	/** El nombre de una casa solo admite letras sin tilde y ningún espacio: «mi montaña» se guarda, y se busca, como «mi_montana». */
	private static String lugar(String nombre) {
		String fin = nombre.endsWith(" force") ? " force" : ""; // Lo mandan los botones «Moverla aquí» e «Ir igualmente».
		String limpio = Normalizer.normalize(nombre.substring(0, nombre.length() - fin.length()).strip(), Normalizer.Form.NFD).replaceAll("\\s+", "_").replaceAll("[^0-9A-Za-z_.+-]", "");
		return limpio.isEmpty() ? nombre : limpio + fin;
	}

	/** El nombre de una de sus casas, aunque no se hayan escrito igual las mayúsculas; o null. */
	private static String suya(CommandDispatcher<CommandSourceStack> comandos, CommandSourceStack quien, String casa) {
		String fin = casa.endsWith(" force") ? " force" : "", nombre = casa.substring(0, casa.length() - fin.length());
		var tiene = comandos.getCompletionSuggestions(comandos.parse("home ", quien)).getNow(null);
		if (tiene == null) {
			return null;
		}
		List<String> l = tiene.getList().stream().map(s -> s.getText()).toList();
		return l.contains(nombre) ? casa : l.stream().filter(nombre::equalsIgnoreCase).findFirst().map(s -> s + fin).orElse(null);
	}

	/** La parte del comando que más se parece a lo escrito, si hay una o dos letras de diferencia; o null. */
	private static String cercana(CommandSourceStack quien, CommandNode<CommandSourceStack> partes, String raiz, String escrita) {
		List<String> hay = partes.getChildren().stream()
			.filter(h -> h instanceof LiteralCommandNode && h.canUse(quien) && Ordenes.sirve(quien, raiz, h.getName())).map(CommandNode::getName).toList();
		return Ordenes.parecido(escrita, hay);
	}

	/** Antes de ejecutar un comando de los que ve un jugador. @return si no se entiende y ya se le ha explicado */
	public static boolean explicar(ServerPlayer j, CommandSourceStack quien, String raiz, ParseResults<CommandSourceStack> orden) {
		// Sin partes es que el comando no está en este servidor, como /musica sin su mod: contesta Minecraft.
		if (!Ordenes.visible(raiz) || orden.getContext().getNodes().isEmpty()) {
			return false;
		}
		CommandContextBuilder<CommandSourceStack> fin = orden.getContext().getLastChild();
		boolean sobra = Commands.getParseException(orden) != null;
		if (!sobra && fin.getCommand() != null) {
			return false;
		}
		String[] p = orden.getReader().getString().strip().split("\\s+", 3);
		String parte = p.length > 1 ? p[1] : "", resto = p.length > 2 ? p[2] : "";
		CommandNode<CommandSourceStack> n = orden.getContext().getNodes().getFirst().getNode(), partes = n.getRedirect() != null ? n.getRedirect() : n;
		// Una parte de administración no existe para los demás: si no, se les contestaba «» no es válido.
		boolean conocida = partes.getChild(parte) instanceof LiteralCommandNode<CommandSourceStack> l && l.canUse(quien);
		String cerca = conocida || parte.isEmpty() ? null : cercana(quien, partes, raiz, parte), muestra;
		if (cerca != null) {
			muestra = "/" + raiz + " " + cerca + (resto.isEmpty() ? "" : " " + resto);
		} else {
			muestra = muestra(raiz, conocida ? parte : "", conocida ? resto : parte);
		}
		// Una palabra «no existe»; un valor que no sirve, como «mil» en vez de 1000, «no es válido».
		boolean valor = conocida || raiz.equals("pagar") && !resto.isEmpty();
		MutableComponent aviso = Texto.aviso(
			cerca != null ? "&cNo existe «" + limpio(parte) + "». ¿Querías escribir "
				: !sobra ? "&cFalta una parte del comando. Prueba con "
				: valor ? "&c«" + limpio(resto) + "» no es válido. Prueba con "
				: "&cNo existe «" + limpio(parte + (resto.isEmpty() ? "" : " " + resto)) + "». Prueba con "
		);
		// Lo que hay que completar se escribe en el chat; lo que abre una ventana se abre.
		boolean entera = muestra.indexOf(' ') < 0 || muestra.equals("/parcela libres") || muestra.equals("/parcela lista");
		aviso.append(entera ? Texto.boton("&e[" + muestra + "]", muestra, "&7Haz clic para abrirlo") : Texto.sugerir("&e[" + muestra + "]", muestra, "&7Haz clic para escribirlo"));
		j.sendSystemMessage(aviso.append(Texto.de(cerca != null ? "&f?" : "&f.")));
		return true;
	}

	/** Un ejemplo que funciona, con el nombre que ya se haya escrito. */
	private static String muestra(String raiz, String parte, String resto) {
		String primero = resto.split("\\s+", 2)[0], nombre = primero.matches("\\.?[A-Za-z][0-9A-Za-z_]{1,20}") ? primero : "Ana";
		return switch (raiz + (parte.isEmpty() ? "" : " " + parte)) {
			case "casa", "casa guardar" -> "/casa guardar choza";
			case "casa borrar" -> "/casa borrar choza";
			case "casa renombrar" -> "/casa renombrar choza taller";
			case "casa lista" -> "/casa lista";
			case "amigos", "amigos añadir" -> "/amigos añadir " + nombre;
			case "amigos quitar" -> "/amigos quitar " + nombre;
			case "correo", "correo enviar" -> "/correo enviar " + nombre + " ¡Hola!";
			case "mensaje" -> "/mensaje " + nombre + " ¡Hola!";
			case "pagar" -> "/pagar " + nombre + " 100";
			case "parcela reclamar" -> "/parcela libres";
			case "parcela permisos" -> "/parcela permisos dar " + nombre;
			case "parcela dejar", "parcela restaurar", "parcela visitar" -> "/parcela lista";
			case "mercado precio" -> "/mercado precio 100";
			default -> "/" + raiz;
		};
	}

	/** Lo escrito por el jugador, corto y sin códigos de color. */
	static String limpio(String s) {
		String l = s.replace("&", "").replace("§", "");
		return l.length() > 30 ? l.substring(0, 30) + "…" : l;
	}

	/** Al ejecutarlo, el juego no ha encontrado a quien se nombra. */
	public static boolean sinJugador(CommandSourceStack quien, Object fallo) {
		if (fallo != EntityArgument.NO_PLAYERS_FOUND || !(quien.getEntity() instanceof ServerPlayer j) || !Sesion.iniciada(j)) {
			return false;
		}
		j.sendSystemMessage(Texto.aviso("&cNo hay nadie en línea con ese nombre. ").append(Texto.boton("&e[Ver quién está]", "/ir", "&7Haz clic para abrir la lista")));
		return true;
	}

	/** La copia de una parte de un comando que se manda a los jugadores, con el argumento en español. En el servidor conserva su nombre. */
	public static <S> ArgumentBuilder<S, ?> enEspanol(CommandNode<S> padre, CommandNode<S> parte, ArgumentBuilder<S, ?> copia) {
		if (!(parte instanceof ArgumentCommandNode<S, ?> a) || a.getType() instanceof SignedArgument<?>) {
			return copia; // La firma de los mensajes incluye el nombre del argumento.
		}
		String es = "target".equals(a.getName()) && deJugador(a.getType()) ? "jugador" : ARGUMENTOS.get(a.getName());
		if (es == null || padre.getChildren().stream().anyMatch(h -> h != parte && es.equals(ARGUMENTOS.getOrDefault(h.getName(), h.getName())))) {
			return copia;
		}
		return traducido(a, es, copia);
	}

	private static boolean deJugador(ArgumentType<?> tipo) {
		return tipo instanceof StringArgumentType || tipo instanceof EntityArgument || tipo instanceof GameProfileArgument;
	}

	private static <S, T> ArgumentBuilder<S, ?> traducido(ArgumentCommandNode<S, T> a, String es, ArgumentBuilder<S, ?> copia) {
		RequiredArgumentBuilder<S, T> b = RequiredArgumentBuilder.<S, T>argument(es, a.getType()).suggests(a.getCustomSuggestions()).requires(copia.getRequirement()).executes(copia.getCommand());
		return copia.getRedirect() == null ? b : b.forward(copia.getRedirect(), copia.getRedirectModifier(), copia.isFork());
	}
}
