package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import java.security.SecureRandom;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.level.ServerPlayer;

/**
 * Unir la cuenta de Bedrock con la de Java, para jugar en las dos con la misma partida: la de Java. El código lo da siempre Java y se
 * escribe en Bedrock. Al revés bastaría con engañar a alguien para que escribiera uno ajeno y quedarse con su cuenta.
 */
public final class Cuentas {
	/** Con quién juega una cuenta de Bedrock unida. */
	public record Java(UUID id, String nombre) {
	}

	private record Codigo(UUID java, String nombre, long caduca) {
	}

	private record Fallos(int cuantos, long hasta) {
	}

	private static final int MINUTOS = 10;
	private static final long DURA = MINUTOS * 60_000L;
	private static final int INTENTOS = 5;
	private static final SecureRandom AZAR = new SecureRandom();
	/** Lo mismo que guarda {@link Parcelas}: Floodgate pregunta desde otro hilo. */
	private static final Map<UUID, Java> UNIDAS = new ConcurrentHashMap<>();
	private static final Map<String, Codigo> CODIGOS = new HashMap<>();
	private static final Map<UUID, Fallos> FALLOS = new HashMap<>();

	private Cuentas() {
	}

	public static void cargar() {
		UNIDAS.clear();
		UNIDAS.putAll(Parcelas.unidas());
	}

	/** La cuenta de Java de esta de Bedrock, o null. */
	public static Java de(UUID bedrock) {
		return UNIDAS.get(bedrock);
	}

	/** Con qué cuenta juega: si es una de Bedrock unida, la de Java. En la otra, las monedas quedarían fuera de su alcance. */
	static UUID titular(UUID id) {
		Java java = UNIDAS.get(id);
		return java == null ? id : java.id();
	}

	/** Si esta cuenta de Java tiene unida una de Bedrock. */
	static boolean unida(UUID java) {
		return bedrock(java) != null;
	}

	/** La cuenta de Bedrock unida a esta de Java, o null. */
	static UUID bedrock(UUID java) {
		for (Map.Entry<UUID, Java> e : UNIDAS.entrySet()) {
			if (e.getValue().id().equals(java)) {
				return e.getKey();
			}
		}
		return null;
	}

	private static void guardar(UUID bedrock, Java java) {
		if (java == null) {
			UNIDAS.remove(bedrock);
			Parcelas.unidas().remove(bedrock);
		} else {
			UNIDAS.put(bedrock, java);
			Parcelas.unidas().put(bedrock, java);
		}
		Parcelas.guardar();
	}

	/** Con la cuenta de Bedrock se entra sin contraseña; si está unida a una de Java, la de esta sí se puede cambiar. */
	static boolean sinContrasena(ServerPlayer j) {
		return Bedrock.es(j) && bedrock(j.getUUID()) == null;
	}

	/** Lo que en Bedrock no se puede tener. Es el único sitio donde se cuenta: lleva aquí quien busca el chat de voz y el botón de Ajustes. */
	static void java(ServerPlayer j) {
		Ventanas.abrir(
			j, "&lLa versión de Java", true, DialogAction.CLOSE,
			List.of(Ventanas.texto("&fCon Minecraft Java, en un ordenador, desbloqueas todo CalvosCraft:\n\n&e• &fChat de voz con quien tengas cerca\n&e• &fMapa grande y tus amigos en el minimapa\n&e• &fShaders, con luces y reflejos\n&e• &fMenús y avisos con su propio dibujo\n\n&fDescarga gratis CalvosCraft Launcher en\n&b&lminecraft.calvos.gg")),
			List.of(), bedrock(j.getUUID()) != null ? List.of() : List.of(Ventanas.boton("&fUnir mis cuentas", "&7Juega en los dos con la misma partida", 220, Ventanas.orden("/vincular"))), Ventanas.boton("Cerrar", null, 100, null), 1
		);
	}

	/** Quien cambia de nombre en Java también lo cambia aquí. */
	static void alEntrar(ServerPlayer j) {
		UUID bedrock = bedrock(j.getUUID());
		String nombre = j.getGameProfile().name();
		if (bedrock != null && !UNIDAS.get(bedrock).nombre().equals(nombre)) {
			guardar(bedrock, new Java(j.getUUID(), nombre));
		}
	}

	static void abrir(ServerPlayer j) {
		UUID bedrock = bedrock(j.getUUID());
		if (bedrock != null) {
			Ventanas.abrir(
				j, "&lCuentas unidas", true, DialogAction.CLOSE,
				List.of(Ventanas.texto("&fTu cuenta de Bedrock, &b" + Parcelas.nombre(bedrock) + "&f, está unida a &b" + j.getGameProfile().name() + "&f. En las dos usas la misma partida.")), List.of(),
				List.of(Ventanas.boton("&cSeparar las cuentas", "&7Pide confirmación", 220, Ventanas.orden("/vincular separar"))), Ventanas.boton("Cerrar", null, 100, null), 1
			);
		} else if (Bedrock.es(j)) {
			Ventanas.abrir(
				j, "&lUnir con Java", true, DialogAction.CLOSE,
				List.of(Ventanas.texto("&fUsa en Bedrock la partida que tienes en Java.\n\n&f1. Entra desde Java y escribe &e/vincular&f.\n2. Escribe aquí el código que recibas.")), List.of(Ventanas.campo("codigo", "Código de 6 cifras", 16)),
				List.of(Ventanas.principal(Ventanas.boton("&a&lContinuar", null, 220, Ventanas.plantilla("vincular $(codigo)")))), Ventanas.boton("Cerrar", null, 100, null), 1
			);
		} else {
			String c = nuevo(j);
			Ventanas.abrir(
				j, "&lUnir con Bedrock", true, DialogAction.CLOSE,
				List.of(
					Ventanas.texto("&fUsa en Bedrock la partida que tienes en Java."), Ventanas.texto("&fTu código\n&e&l" + c.substring(0, 3) + " " + c.substring(3)),
					Ventanas.texto("&f1. Entra en el servidor desde Bedrock.\n2. Escribe &e/vincular " + c + "&f.\n\n&7Caduca en " + MINUTOS + " minutos. No se lo des a nadie:\n&7quien lo escriba entrará en tu cuenta.")
				), List.of(),
				List.of(Ventanas.boton("Cerrar", null, 120, null)), null, 1
			);
		}
	}

	/** El que ya tenía, si no ha caducado: cerrar la ventana no debe invalidar el que se acaba de copiar. */
	private static String nuevo(ServerPlayer j) {
		long ahora = System.currentTimeMillis();
		CODIGOS.values().removeIf(c -> c.caduca <= ahora);
		for (Map.Entry<String, Codigo> e : CODIGOS.entrySet()) {
			if (e.getValue().java.equals(j.getUUID())) {
				e.setValue(new Codigo(j.getUUID(), j.getGameProfile().name(), ahora + DURA));
				return e.getKey();
			}
		}
		String c;
		do {
			c = String.format("%06d", AZAR.nextInt(1_000_000));
		} while (CODIGOS.containsKey(c));
		CODIGOS.put(c, new Codigo(j.getUUID(), j.getGameProfile().name(), ahora + DURA));
		return c;
	}

	/** Lo escrito en Bedrock: primero se explica qué va a pasar y, al confirmar, se unen. */
	static void codigo(ServerPlayer j, String escrito, boolean confirmado) {
		if (bedrock(j.getUUID()) != null) {
			abrir(j);
			return;
		}
		if (!Bedrock.es(j)) {
			j.sendSystemMessage(Texto.aviso("&cUsa el código en Bedrock. Entra en el servidor desde allí y escribe &e/vincular " + escrito));
			return;
		}
		long ahora = System.currentTimeMillis();
		FALLOS.values().removeIf(f -> f.hasta <= ahora);
		Fallos antes = FALLOS.get(j.getUUID());
		if (antes != null && antes.cuantos >= INTENTOS) {
			j.sendSystemMessage(Texto.aviso("&cHas escrito demasiados códigos incorrectos. Inténtalo de nuevo dentro de " + MINUTOS + " minutos."));
			return;
		}
		Codigo c = CODIGOS.get(escrito);
		if (c == null || c.caduca <= ahora) {
			FALLOS.put(j.getUUID(), new Fallos(antes == null ? 1 : antes.cuantos + 1, ahora + DURA));
			j.sendSystemMessage(Texto.aviso("&cEse código no es correcto o ha caducado. Entra desde Java y escribe &e/vincular &cpara recibir otro."));
			return;
		}
		String suyo = j.getGameProfile().name();
		if (!confirmado) {
			Ventanas.abrir(
				j, "&l¿Unir con " + c.nombre + "?", true, DialogAction.CLOSE,
				List.of(Ventanas.texto(
					"&fAl entrar desde Bedrock usarás la partida de &b" + c.nombre + "&f: su inventario, sus monedas y sus parcelas. Tus amigos también pasan a ella.\n\n&eEl contenido de " + suyo
						+ " no se añade. &fQuedará guardado, pero no podrás usarlo mientras las cuentas estén unidas. Si quieres conservar algún objeto, entrégaselo antes a " + c.nombre + "."
				)), List.of(),
				List.of(
					Ventanas.principal(Ventanas.boton("&a&lUnir las cuentas", null, 220, Ventanas.orden("/vincular " + escrito + " confirmar"))), Ventanas.boton("Ahora no", null, 220, null)
				), null, 1
			);
			return;
		}
		if (Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.aviso("&cEstás en combate. Une las cuentas cuando termine."));
			return;
		}
		CODIGOS.remove(escrito);
		if (bedrock(c.java) != null) {
			j.sendSystemMessage(Texto.aviso("&c" + c.nombre + " ya está unida a otra cuenta de Bedrock."));
			return;
		}
		guardar(j.getUUID(), new Java(c.java, c.nombre));
		Vinculos.unir(j.getUUID(), c.java, c.nombre);
		Recorrido.unir(j.getUUID(), c.java);
		Amistades.trasladar(j.getUUID(), c.java);
		Invitados.trasladar(j.getUUID(), c.java);
		CalvosCraft.LOG.info("Cuentas unidas: {} ({}) juega como {} ({})", suyo, j.getUUID(), c.nombre, c.java);
		ServerPlayer enJava = CalvosCraft.servidor().getPlayerList().getPlayer(c.java);
		if (enJava != null) {
			enJava.sendSystemMessage(Texto.aviso("&aTu cuenta de Bedrock, " + suyo + ", ya está unida a esta. &fSi no has sido tú, escribe &e/vincular separar&f."));
		}
		j.connection.disconnect(Component.literal("Cuentas unidas. Vuelve a entrar y jugarás como " + c.nombre + "." + (enJava != null ? " Antes, sal del servidor en Java." : "")));
	}

	static void preguntarSeparar(ServerPlayer j) {
		UUID bedrock = bedrock(j.getUUID());
		if (bedrock == null) {
			abrir(j);
			return;
		}
		Ventanas.abrir(
			j, "&l¿Seguro que quieres separar las cuentas?", true, DialogAction.CLOSE,
			List.of(Ventanas.texto("&fTu partida y tus amigos permanecen en &b" + j.getGameProfile().name() + "&f, en Java.\n\nAl entrar desde Bedrock volverás a ser &b" + Parcelas.nombre(bedrock) + "&f, con el contenido anterior a la unión.")), List.of(),
			List.of(Ventanas.boton("&fNo, mantenerlas unidas", null, 220, null), Ventanas.boton("&cSí, separarlas", null, 220, Ventanas.orden("/vincular separar confirmar"))), null, 1
		);
	}

	static void separar(ServerPlayer j) {
		UUID bedrock = bedrock(j.getUUID());
		if (bedrock == null) {
			abrir(j);
			return;
		}
		boolean desdeBedrock = Bedrock.es(j);
		if (desdeBedrock && Combate.enCombate(j)) {
			j.sendSystemMessage(Texto.aviso("&cEstás en combate. Separa las cuentas cuando termine."));
			return;
		}
		String nombre = Parcelas.nombre(bedrock);
		guardar(bedrock, null);
		Recorrido.unir(bedrock, j.getUUID());
		CalvosCraft.LOG.info("Cuentas separadas: {} ({}) y {} ({})", nombre, bedrock, j.getGameProfile().name(), j.getUUID());
		if (desdeBedrock) {
			j.connection.disconnect(Component.literal("Cuentas separadas. Vuelve a entrar y jugarás como " + nombre + "."));
		} else {
			j.sendSystemMessage(Texto.aviso("&aCuentas separadas. &fAl entrar desde Bedrock volverás a ser &b" + nombre + "&f."));
		}
	}
}
