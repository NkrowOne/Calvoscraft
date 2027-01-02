package gg.calvos.craft.juego;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;

/**
 * Qué comandos ve y puede usar quien no es administrador, de los nuestros, de Minecraft y de los demás mods.
 * Uno nuevo, venga de donde venga, no les sale ni les funciona hasta añadirlo aquí. Los administradores los tienen todos.
 */
public final class Ordenes {
	/** Los que salen al escribir «/», con las partes que sirven a un jugador; sin partes, el comando entero. */
	private static final Map<String, Set<String>> VISIBLES = new HashMap<>();
	/**
	 * Funcionan, pero no salen: abreviaturas, costumbres de otros servidores y la entrada con contraseña.
	 * Aquí no puede ir nada que ejecute un botón: el juego pide confirmación para los comandos que no conoce.
	 */
	private static final Set<String> OCULTOS = Set.of(
		"help", "menu", "p", "spawn", "back", "tell", "w", "login", "register",
		// Los nombres de antes: los nuevos están en Nombres.
		"home", "homes", "sethome", "delhome", "tpa", "tpahere", "tpaccept", "tpdeny", "msg", "r", "mail", "ignore", "sit", "polydex", "calvas", "audioplayer", "suerte"
	);
	/** Partes que funcionan sin salir en la lista. */
	private static final Map<String, Set<String>> PARTES_OCULTAS = Map.ofEntries(
		Map.entry("contrarreloj", Set.of("ver", "volver")), Map.entry("exponer", Set.of("objeto", "ver", "ir", "poner", "recoger")), Map.entry(Recorrido.CLAVE, Set.of("guiar", "luego", "libre", "trompeta", "dejar")), Map.entry("parcela", Set.of("ir", "ver", "quedarme", "amigo", "gusta")), Map.entry("amigos", Set.of("ficha", "pagina", "cancelar", "esconder", "sitio", "contestar", "colgar", "seguir", "ubicacion", "invitado")), Map.entry("monedas", Set.of("enviar")), Map.entry("skin", Set.of("set", "clear", "reset", "refresh")),
		Map.entry("musica", Set.of("grabar", "subida")), Map.entry("mercado", Set.of("precio", "pedido", "encargo", "entregar", "recoger", "cancelar")), Map.entry("misiones", Set.of("entregar", "camino", "aceptar", "tienda", "empezar", "luego")),
		Map.entry("taller", Set.of("bazar", "complementos", "reparar", "grabar", "borrar", "comprar", "comprado", "quitar", "ver", "poner", "objeto", "recuperar", "espalda", "aspecto", "materiales", "canjear", "canjeado")), Map.entry("comida", Set.of("comprar")), Map.entry("instrumentos", Set.of("ver", "probar", "oir")), Map.entry("paquetes", Set.of("ver", "recuperar", "mision")), Map.entry("casino", Set.of("girar", "jugar", "megaloot", "veta", "caida", "cohete", "torre", "garra", Barra.CLAVE)), Map.entry("fiesta", Set.of("pase", "bebida", "votar", "pinchar", "botella", "bailar", "marcas")), Map.entry("recetas", Set.of("tema")), Map.entry("polymer", Set.of("creative")), Map.entry("account", Set.of("changePassword"))
	);
	/** Lo que se escribe por costumbre o por intuición, y lo que se quería decir. Se compara sin tildes ni mayúsculas. */
	private static final Map<String, String> COSTUMBRES = new HashMap<>();
	/** Lo que escribe quien busca el chat de voz o el mapa. */
	private static final Set<String> VOZ = Set.of("voicechat", "voz", "voice", "vc", "micro", "microfono", "micrófono", "hablar", "chatdevoz"), MAPA = Set.of("mapa", "map", "minimapa", "minimap");

	static {
		for (String nombre : new String[] {
			"ayuda", "ivy", "novedades", "discord",
			"creativo", "muebles", "exponer", "baul", "mochila", "paquetes",
			"ciudad", "salvaje", "tumba", "noria", "casa", "pasaporte",
			"perfil", "rango", "pagar", "mercado", "armeria", "arsenal", "taller", "sastreria", "bazar", "instrumentos", "comida", "inmobiliaria", "misiones", "calvomatica", "casino", "fiesta", "clasificacion", "sebusca", "juegos", "globo", "concurso", "caza", "descubrir", "tesoro", "base",
			"ir", "traer", "aceptar", "rechazar", "mensaje", "responder", "correo", "ignorar",
			"contraseña", "vincular", "sentarse", "recetas", "gestos", "mano", "java"
		}) {
			VISIBLES.put(nombre, Set.of());
		}
		VISIBLES.put("amigos", Set.of("añadir", "aceptar", "rechazar", "quitar", "llamar", "mapa", "invitar"));
		VISIBLES.put("contrarreloj", Set.of("tejados", "rio", "marcas", "salir"));
		VISIBLES.put("parcela", Set.of("permisos", "lista", "libres", "ambiente", "fotos", "visitar", "pasear", "reclamar", "info", "opciones", "restaurar", "dejar"));
		VISIBLES.put("musica", Set.of("mias", "subir", "borrar", "eliminar"));
		VISIBLES.put("mercado", Set.of("encargos", "pedir"));
		VISIBLES.put("misiones", Set.of("recados"));
		Fiestas.claves().forEach(f -> VISIBLES.put(f, Set.of("recuperar")));
		VISIBLES.put("rumor", Set.of("seguir", "dejar", "otro"));
		VISIBLES.put("taller", Set.of("reparar", "aspectos", "armas", "escudos", "feria", "vitrina"));
		VISIBLES.put("monedas", Set.of("estatua", "premios", "ganar"));
		VISIBLES.put("skin", Set.of("nombre", "quitar"));
		VISIBLES.put("voicechat", Set.of("invite", "join", "leave"));

		costumbre("ciudad", "plaza", "inicio", "lobby", "hub");
		costumbre("salvaje", "explorar", "mundo", "rtp", "wild");
		costumbre("tumba", "muerte", "tumbas");
		costumbre("casa", "volver", "warp");
		costumbre("casa lista", "casas", "warps");
		costumbre("casa guardar", "guardarcasa", "setcasa", "crearcasa", "nuevacasa", "ponercasa", "setwarp");
		costumbre("casa borrar", "borrarcasa", "eliminarcasa", "quitarcasa", "delwarp");
		costumbre("parcela", "parcelas", "terreno", "plot", "claim", "reclamar");
		costumbre("parcela visitar", "visitar");
		costumbre("parcela pasear", "pasear", "paseo", "verparcelas", "visitas");
		costumbre("base", "bases", "proteger", "proteccion", "protector", "torreta", "torretas", "atril", "centinela");
		costumbre("amigos", "amigo", "amistad", "amistades", "solicitudes", "friend", "friends");
		costumbre("amigos llamar", "llamar", "llamada", "telefono", "call");
		costumbre("amigos invitar", "invitados", "invitado", "traeaunamigo", "referidos", "referido", "refer", "padrino", "apadrinar");
		costumbre("juegos invitar", "invitar", "invitacion", "invite");
		costumbre("parcela permisos", "permisos", "permiso", "permitir", "trust");
		costumbre("creativo", "creative", "gmc", "construccion");
		costumbre("baul", "cofre", "almacen", "ec", "enderchest");
		costumbre("mochila", "mochilas", "backpack", "backpacks", "bp", "macuto", "zurron");
		costumbre("paquetes", "paquete", "paqueteria", "locker", "taquilla", "taquillas", "envio", "envios", "mispaquetes", "parcel", "parcels");
		costumbre("paquetes enviar", "enviarpaquete", "regalar", "mandar", "gift");
		costumbre("paquetes recoger", "recogerpaquete", "recogerpaquetes", "recoger", "mibuzon");
		costumbre("fiesta", "fiestas", "discoteca", "salafiestas", "vip", "fotomaton", "club");
		costumbre("casino", "tragaperras", "ruleta", "rueda", "slots", "bote", "megaloot", "cohete", "blackjack", "veintiuna", "apostar");
		costumbre("mercado", "tienda", "comprar", "vender", "shop", "store");
		costumbre("inmobiliaria", "inmobiliario", "parcelasenventa", "venderparcela", "comprarparcela", "terrenos", "vivienda", "subasta", "realestate");
		costumbre("sastreria", "sastre", "ropa", "tiendaderopa", "comprarmochila");
		costumbre("armeria", "armas", "arma", "armero", "kit", "kits", "armadura", "armaduras", "pociones");
		costumbre("taller", "reparar", "repair", "fix", "yunque", "anvil", "roque", "herrero", "herreria", "forja", "encantar", "enchant", "desguazar");
		costumbre("arsenal", "aspectos", "aspecto", "skins", "armasespeciales", "armaslocas", "fausto", "escudos");
		costumbre("bazar", "gus", "objetosraros", "juguetes");
		costumbre("instrumentos", "instrumento", "musicalvos", "radio", "radiocalvos", "lola", "tiendademusica", "guitarra", "trompeta");
		costumbre("comida", "pizza", "pizzas", "pizzeria", "pizzacalva", "vito", "restaurante", "comer", "food");
		costumbre("sastreria", "complementos", "espalda");
		costumbre("taller vitrina", "vitrina");
		costumbre("mercado encargos", "encargos", "pedidos", "pedido", "secompra");
		costumbre("misiones recados", "recados", "recado");
		costumbre("parcela ambiente", "ambiente", "ambientes");
		costumbre("monedas", "dinero", "saldo", "money", "balance", "bal");
		costumbre("pagar", "enviar", "pay");
		costumbre("misiones", "mision", "vecinos", "quest", "quests");
		costumbre("perfil", "miperfil", "profile");
		costumbre("perfil hoy", "encargo");
		costumbre("perfil coleccion", "coleccion", "premios", "cosmeticos");
		costumbre("perfil progresos", "progreso", "progresos", "logros", "stats");
		costumbre("perfil semana", "semana", "semanal", "semanales", "weekly");
		costumbre("perfil notificaciones", "notificaciones", "notificacion", "avisos", "silenciar", "notifications", "mute");
		costumbre("rango", "rangos", "nivel", "niveles", "rank", "ranks", "level", "rangodevecino");
		costumbre("perfil titulos", "titulo", "titulos");
		costumbre("perfil gorros", "gorro", "gorros", "sombreros");
		costumbre("perfil auras", "aura", "auras");
		costumbre("perfil entradas", "entrada", "entradas");
		costumbre("perfil objetos", "objetos", "misobjetos");
		costumbre("clasificacion", "ranking", "top");
		costumbre("sebusca", "recompensa", "recompensas", "buscados", "cartel", "carteles", "bounty", "bounties", "wanted");
		costumbre("juegos", "juego", "minijuegos", "minijuego", "jugar", "games", "eventos", "evento");
		costumbre("contrarreloj", "contrareloj", "crono", "cronometro", "carreras", "parkour", "tejados");
		costumbre("juegos reglas guardia", "guardia", "guardias", "fortaleza", "oleadas");
		costumbre("globo", "carga", "globodecarga", "airdrop", "suministros");
		costumbre("concurso", "concursos", "obras", "votar", "obra", "contest");
		costumbre("caza", "cazar", "nochedecaza", "criaturas", "monstruos", "hunt");
		costumbre("descubrir", "descubre", "lugares", "lugar", "ruta", "turismo", "estatuas", "monumentos");
		costumbre(Recorrido.CLAVE, "sellos", "sello", "recorrido", "novato", "empezar", "tutorial", "guia", "primerospasos");
		costumbre("descubrir mundo", "exploracion", "construcciones", "estructuras", "mundolibre");
		costumbre("tesoro", "tesoros", "mapatesoro", "mapadeltesoro", "cabecilla", "cabecillas");
		costumbre("rumor", "rumores", "rumordeldia", "pista", "pistas");
		costumbre("descubrir mazmorra", "mazmorra", "mazmorras", "dungeon");
		costumbre("ir", "tp", "teleport", "viajar");
		costumbre("traer", "tph");
		costumbre("mensaje", "susurrar", "privado", "dm", "whisper");
		costumbre("responder", "reply");
		costumbre("correo", "carta", "buzon");
		costumbre("ignorar", "bloquear", "block");
		costumbre("contraseña", "clave", "password", "changepassword");
		costumbre("vincular", "unir", "unircuentas", "enlazar", "cuentas", "link", "linkaccount");
		costumbre("discord", "ds", "comunidad", "soporte");
		costumbre("discord vincular", "vinculardiscord", "linkdiscord", "discordlink");
		costumbre("vincular separar", "desvincular", "unlink", "unlinkaccount");
		costumbre("sentarse", "sentar", "silla");
		costumbre("recetas", "receta", "recipes", "crafteo", "crafteos");
		costumbre("mano", "offhand", "otramano", "segundamano", "manosecundaria", "cambiarmano");
		costumbre("gestos", "gesto", "emote", "emotes", "bailar", "baile", "bailes", "animaciones");
		costumbre("musica", "cancion", "canciones", "disco", "discos", "music");
		costumbre("muebles", "mueble", "decoracion");
		costumbre("exponer", "expositor", "expositores", "exponerobjetos", "exposicion", "peana", "vitrinas", "museo", "trofeos");
		costumbre("ivy", "pregunta", "preguntar", "duda");
		costumbre("novedades", "novedad", "cambios", "actualizacion", "actualizaciones", "version", "changelog", "news");
		costumbre("ayuda", "comandos", "commands");
	}

	private static void costumbre(String es, String... escritos) {
		for (String e : escritos) {
			COSTUMBRES.put(e, es);
		}
	}

	private Ordenes() {
	}

	/** Si es uno de los comandos de los jugadores, con tildes o sin ellas. */
	static boolean visible(String nombre) {
		return VISIBLES.keySet().stream().anyMatch(v -> llana(v).equals(llana(nombre)));
	}

	static boolean admin(ServerPlayer j) {
		return j.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	static boolean admin(CommandSourceStack quien) {
		return quien.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/** Si esta parte de un comando va en la lista que recibe el juego de cada jugador. */
	public static boolean ve(CommandNode<?> padre, CommandNode<?> parte, CommandSourceStack quien) {
		if (admin(quien)) {
			return true;
		}
		if (padre instanceof RootCommandNode) {
			return VISIBLES.containsKey(parte.getName()) && !Fiestas.fuera(parte.getName()) && !(parte.getName().equals("voicechat") && quien.getPlayer() != null && Bedrock.es(quien.getPlayer()));
		}
		Set<String> sirven = VISIBLES.getOrDefault(padre.getName(), Set.of());
		return sirven.isEmpty() || sirven.contains(parte.getName());
	}

	/**
	 * Si un comando tiene partes que no salen en la lista pero que usan los botones. Minecraft pide confirmar lo que no reconoce: a estos se les añade un texto libre, que no se sugiere.
	 * En Bedrock no hace falta, y ahí sí se vería.
	 */
	public static boolean guarda(CommandNode<?> orden, CommandSourceStack quien) {
		return !admin(quien) && (PARTES_OCULTAS.containsKey(orden.getName()) || Fiestas.claves().contains(orden.getName())) && !VISIBLES.getOrDefault(orden.getName(), Set.of()).isEmpty()
			&& !(quien.getPlayer() != null && Bedrock.es(quien.getPlayer()));
	}

	/** Si este jugador puede usar esa parte del comando. */
	static boolean sirve(CommandSourceStack quien, String raiz, String parte) {
		return admin(quien) || vale(raiz, parte);
	}

	private static boolean vale(String raiz, String parte) {
		Set<String> sirven = VISIBLES.get(raiz);
		return OCULTOS.contains(raiz) || sirven != null && (sirven.isEmpty() || parte.isEmpty() || sirven.contains(parte))
			|| PARTES_OCULTAS.getOrDefault(raiz, Set.of()).contains(parte) || Fiestas.claves().contains(raiz) && Fiestas.PARTES.contains(parte);
	}

	/** Antes de ejecutar lo que ha escrito un jugador. @return si ya está atendido */
	public static boolean atender(ServerPlayer j, CommandSourceStack quien, String raiz, String parte) {
		if (admin(quien)) {
			return false;
		}
		if (raiz.equals("help")) {
			if (j.level().dimension() != CalvosCraft.LIMBO) {
				Ventanas.ayuda(j);
			}
			return true;
		}
		if (Bedrock.es(j) && VOZ.contains(Escritura.limpio(raiz).toLowerCase())) {
			j.sendSystemMessage(Texto.aviso("&fEl chat de voz solo está en la versión de Java, que desbloquea todo CalvosCraft. ").append(Texto.boton("&e[Más información]", "/java", "")));
			return true;
		}
		if (vale(raiz, parte)) {
			return false;
		}
		String busca = Escritura.limpio(raiz).toLowerCase();
		Necesita.Experiencia necesita = VOZ.contains(busca) ? Necesita.Experiencia.VOZ : MAPA.contains(busca) ? Necesita.Experiencia.MAPA : null;
		if (necesita != null && Necesita.falta(j, necesita)) {
			if (Bedrock.es(j)) {
				j.sendSystemMessage(Texto.aviso("&f" + necesita.bedrock));
			} else if (!Necesita.avisar(j, necesita)) {
				j.sendSystemMessage(Texto.aviso("&fPara usar «" + necesita.titulo + "» necesitas nuestros mods. ").append(Texto.propio("&a[Ver opciones]", Ventanas.MODPACK, "&7Launcher o modpack")));
			}
			return true;
		}
		CommandNode<CommandSourceStack> todos = quien.getServer().getCommands().getDispatcher().getRoot();
		String parecido = parecido(raiz, VISIBLES.keySet().stream().filter(v -> todos.getChild(v) == null || todos.getChild(v).canUse(quien)).toList());
		MutableComponent aviso = Texto.aviso("&cEl comando «/" + Escritura.limpio(raiz) + "» no está disponible. ");
		j.sendSystemMessage(parecido == null
			? aviso.append(Texto.boton("&e[Ver los comandos]", "/ayuda", "&7Abre la ayuda")).append(" ").append(Texto.propio("&d[Preguntar a Ivy]", Ventanas.IVY, "&7También puedes escribir &e/ivy &7y tu pregunta"))
			: aviso.append(Texto.de("&f¿Querías escribir ")).append(Texto.sugerir("&e[/" + parecido + "]", "/" + parecido, "&7Haz clic para escribirlo")).append(Texto.de("&f?")));
		return true;
	}

	/** El que más se parece, si hay una o dos letras de diferencia; o null. */
	static String parecido(String raiz, Iterable<String> entre) {
		String llana = llana(raiz), mejor = null;
		int menos = llana.length() < 5 ? 2 : 3;
		for (String v : entre) {
			int n = distancia(llana, llana(v));
			if (n < menos) {
				menos = n;
				mejor = v;
			}
		}
		return mejor;
	}

	private static int distancia(String a, String b) {
		int[] antes = new int[b.length() + 1];
		for (int i = 0; i <= b.length(); i++) {
			antes[i] = i;
		}
		int[] anterior = antes;
		for (int i = 1; i <= a.length(); i++) {
			int[] ahora = new int[b.length() + 1];
			ahora[0] = i;
			for (int k = 1; k <= b.length(); k++) {
				ahora[k] = Math.min(Math.min(ahora[k - 1], antes[k]) + 1, antes[k - 1] + (a.charAt(i - 1) == b.charAt(k - 1) ? 0 : 1));
				if (i > 1 && k > 1 && a.charAt(i - 1) == b.charAt(k - 2) && a.charAt(i - 2) == b.charAt(k - 1)) {
					ahora[k] = Math.min(ahora[k], anterior[k - 2] + 1); // Dos letras cambiadas de sitio son un solo fallo.
				}
			}
			anterior = antes;
			antes = ahora;
		}
		return antes[b.length()];
	}

	static String llana(String s) {
		return Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
	}

	/** «/sethome» y «/home» a secas usan el mismo lugar que «/casa» y los botones del menú. */
	private static String conCasa(String orden) {
		return switch (orden.strip()) {
			case "sethome" -> "sethome casa";
			case "home" -> "casa";
			default -> orden;
		};
	}

	/** «/Baúl» vale como «/baul», «/contrasena» como «/contraseña» y «/tp» como «/ir»: si lo escrito no es un comando que el jugador pueda usar, se busca lo que quería decir. */
	public static String corregir(CommandDispatcher<?> comandos, CommandSourceStack quien, String texto) {
		String raiz = texto.split(" ", 2)[0];
		boolean existe = comandos.getRoot().getChild(raiz) != null;
		if (existe && (admin(quien) || VISIBLES.containsKey(raiz) || OCULTOS.contains(raiz) || PARTES_OCULTAS.containsKey(raiz))) {
			return conCasa(texto);
		}
		String llana = llana(raiz), resto = texto.substring(raiz.length());
		for (String v : VISIBLES.keySet()) {
			if (llana(v).equals(llana)) {
				return v + resto;
			}
		}
		if (!existe && comandos.getRoot().getChild(llana) != null) {
			return conCasa(llana + resto);
		}
		String costumbre = COSTUMBRES.get(llana);
		return costumbre == null ? texto : costumbre + resto;
	}
}
