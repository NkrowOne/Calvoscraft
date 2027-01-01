package gg.calvos.craft.juego;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.CalvosEnlaces;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Noria;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.ObjIntConsumer;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

public final class Comandos {
	static final int ENVIAR_AL_DIA = 500;
	/** Lo que se puede recibir de otros en un día: así no compensa juntar en una cuenta las monedas de muchas. */
	static final int RECIBIR_AL_DIA = 1000;
	static final SuggestionProvider<CommandSourceStack> NOMBRES = (c, b) -> SharedSuggestionProvider.suggest(Parcelas.nombres(b.getRemaining()), b);

	@FunctionalInterface
	interface Accion {
		void hacer(ServerPlayer j, CommandContext<CommandSourceStack> c);
	}

	private Comandos() {
	}

	static int con(CommandContext<CommandSourceStack> c, Accion a) throws CommandSyntaxException {
		ServerPlayer j = c.getSource().getPlayerOrException();
		if (j.level().dimension() == CalvosCraft.LIMBO) {
			return 0;
		}
		a.hacer(j, c);
		return 1;
	}

	/** Lo que solo vale dentro de la ciudad: si no, sería un atajo gratis para escapar del mundo salvaje. */
	static int desdeCasa(CommandContext<CommandSourceStack> c, Accion a) throws CommandSyntaxException {
		return con(c, (j, x) -> {
			if (Viajes.enCasa(j)) {
				a.hacer(j, x);
			}
		});
	}

	/** También para los administradores, que usan lo demás desde cualquier sitio: fuera de la ciudad no hay camino que señalar. */
	private static int enCiudad(CommandContext<CommandSourceStack> c, Consumer<ServerPlayer> a) throws CommandSyntaxException {
		return con(c, (j, x) -> {
			if (Proteccion.ciudad(j)) {
				a.accept(j);
			} else {
				Viajes.soloEnCasa(j);
			}
		});
	}

	/** /noria: al lado, sube o baja; desde otro sitio de la ciudad, señala el camino. */
	static void noria(ServerPlayer j) {
		if (!Noria.usar(j)) {
			guiarANoria(j);
		}
	}

	private static void subirANoria(ServerPlayer j) {
		if (Lugares.enNoria(j)) {
			Noria.subir(j); // Recuerda cómo se baja.
		} else {
			noria(j);
		}
	}

	private static void guiarANoria(ServerPlayer j) {
		if (!Proteccion.ciudad(j)) {
			Viajes.soloEnCasa(j);
		} else if ("noria".equals(Seguimiento.lugar(j))) {
			Seguimiento.dejar(j);
			j.sendSystemMessage(Descubre.camino("noria", false));
		} else {
			Seguimiento.lugar(j, "noria");
			j.sendSystemMessage(Descubre.camino("noria", true));
		}
	}

	static RequiredArgumentBuilder<CommandSourceStack, Integer> numero() {
		return argument("numero", IntegerArgumentType.integer(1, Plano.PARCELAS.size()));
	}

	/** Una parte que solo usan los botones: «/fiesta votar 2». */
	private static LiteralArgumentBuilder<CommandSourceStack> opcion(String parte, ObjIntConsumer<ServerPlayer> a) {
		return literal(parte).then(argument("cual", IntegerArgumentType.integer(1, 9)).executes(c -> desdeCasa(c, (j, x) -> a.accept(j, IntegerArgumentType.getInteger(x, "cual")))));
	}

	static Plano.Parcela cual(CommandContext<CommandSourceStack> c) {
		return Plano.PARCELAS.get(IntegerArgumentType.getInteger(c, "numero") - 1);
	}

	private static int reiniciar(CommandSourceStack quien, int segundos, boolean obliga) {
		Reinicio.pedir(quien.getServer(), segundos, obliga);
		return 1;
	}

	public static void registrar(CommandDispatcher<CommandSourceStack> d) {
		d.register(literal("ayuda").executes(c -> con(c, (j, x) -> Ventanas.ayuda(j))));
		d.register(literal("menu").executes(c -> con(c, (j, x) -> MenuIvy.deLejos(j))));
		d.register(literal("ciudad").executes(c -> con(c, (j, x) -> Viajes.ciudad(j))));
		d.register(
			literal("misiones")
				.executes(c -> con(c, (j, x) -> MenuMisiones.libreta(j)))
				.then(literal("recados").executes(c -> con(c, (j, x) -> Recados.lista(j))))
				.then(literal("camino").then(argument("vecino", StringArgumentType.word()).executes(c -> enCiudad(c, j -> Recados.camino(j, StringArgumentType.getString(c, "vecino"))))))
				.then(literal("entregar").then(argument("vecino", StringArgumentType.word()).executes(c -> enCiudad(c, j -> Recados.entregar(j, StringArgumentType.getString(c, "vecino"))))))
				.then(literal("aceptar").then(argument("vecino", StringArgumentType.word()).executes(c -> enCiudad(c, j -> Recados.aceptar(j, StringArgumentType.getString(c, "vecino"))))))
				.then(literal("tienda").then(argument("vecino", StringArgumentType.word()).executes(c -> enCiudad(c, j -> Recados.tienda(j, StringArgumentType.getString(c, "vecino"))))))
				.then(
					literal("poner").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(argument("jugador", EntityArgument.player()).then(argument("vecino", StringArgumentType.word()).suggests((c, b) -> SharedSuggestionProvider.suggest(Stream.concat(Misiones.vecinos().stream(), Stream.of(Serie.CLAVE)), b)).then(argument("capitulos", IntegerArgumentType.integer(0, Serie.total())).executes(c -> {
							String cual = StringArgumentType.getString(c, "vecino");
							int n = IntegerArgumentType.getInteger(c, "capitulos");
							if (!cual.equals(Serie.CLAVE) && (!Misiones.tiene(cual) || n > Misiones.historia(cual).capitulos.size())) {
								return 0;
							}
							Misiones.poner(EntityArgument.getPlayer(c, "jugador"), cual, n);
							return 1;
						}))))
				)
		);
		d.register(
			literal("reiniciar").requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
				.executes(c -> reiniciar(c.getSource(), 60, false))
				.then(argument("segundos", IntegerArgumentType.integer(0, 600)).executes(c -> reiniciar(c.getSource(), IntegerArgumentType.getInteger(c, "segundos"), false)))
				.then(literal("cancelar").executes(c -> {
					boolean hecho = Reinicio.cancelar(c.getSource().getServer());
					if (!hecho) {
						c.getSource().sendSystemMessage(Texto.aviso("&cNo hay ningún reinicio que se pueda cancelar."));
					}
					return hecho ? 1 : 0;
				}))
				// Lo escribe despliegue/arrancar.sh cuando el alojamiento detiene el contenedor.
				.then(literal("parada").requires(f -> f.getEntity() == null)
					.then(argument("segundos", IntegerArgumentType.integer(0, 600)).executes(c -> reiniciar(c.getSource(), IntegerArgumentType.getInteger(c, "segundos"), true))))
		);
		d.register(literal("tumba").executes(c -> con(c, (j, x) -> MuertesSeguidas.ver(j))));
		MenuBase.registrar(d);
		Recorrido.ordenes(d);
		Deshacer.registrar(d);
		d.register(
			literal("novedades").executes(c -> con(c, (j, x) -> Novedades.abrir(j, 1)))
				.then(argument("numero", IntegerArgumentType.integer(1)).executes(c -> con(c, (j, x) -> Novedades.abrir(j, IntegerArgumentType.getInteger(x, "numero")))))
		);
		d.register(
			literal("descubrir").executes(c -> con(c, (j, x) -> Descubre.pedir(j, Proteccion.ciudad(j) ? "ciudad" : "mundo")))
				.then(literal("mundo").executes(c -> con(c, (j, x) -> Explora.abrir(j))))
				.then(argument("lugar", StringArgumentType.word()).executes(c -> con(c, (j, x) -> Descubre.pedir(j, StringArgumentType.getString(x, "lugar")))))
		);
		d.register(literal("globo").executes(c -> con(c, (j, x) -> Carga.guiar(j))));
		d.register(literal("salvaje").executes(c -> con(c, (j, x) -> Salvaje.viajar(j))));
		d.register(
			literal("noria")
				.executes(c -> con(c, (j, x) -> noria(j)))
				.then(literal("subir").executes(c -> con(c, (j, x) -> subirANoria(j))))
				.then(literal("bajar").executes(c -> con(c, (j, x) -> Noria.bajar(j))))
		);
		d.register(
			literal("ivy")
				.executes(c -> con(c, (j, x) -> Ventanas.ivy(j)))
				.then(argument("mensaje", StringArgumentType.greedyString()).executes(c -> con(c, (j, x) -> IvyChat.preguntar(j, StringArgumentType.getString(x, "mensaje")))))
		);
		var cuantas = IntegerArgumentType.integer(1, 1_000_000);
		d.register(
			literal("monedas")
				.executes(c -> con(c, (j, x) -> MenuMonedas.abrir(j)))
				.then(literal("ganar").executes(c -> con(c, (j, x) -> Ventanas.ganar(j))))
				.then(literal("estatua").executes(c -> con(c, (j, x) -> MenuMonedas.obra(j, Monumento.ultima()))))
				.then(literal("premios").executes(c -> con(c, (j, x) -> MenuColeccion.obra(j, Monumento.actual(), null, false))))
				.then(
					literal("semana").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.executes(c -> semana(c, 0)).then(argument("hace", IntegerArgumentType.integer(0, 11)).executes(c -> semana(c, IntegerArgumentType.getInteger(c, "hace"))))
				)
				.then(literal("enviar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).then(argument("cuantas", cuantas).executes(c -> con(c, Comandos::enviar)))))
				.then(
					literal("dar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).then(argument("cuantas", cuantas).executes(Comandos::regalar)))
				)
				.then(Administracion.saldo("ver"))
				.then(Administracion.ajuste("quitar"))
				.then(Administracion.ajuste("fijar"))
		);
		var perfil = literal("perfil").executes(c -> con(c, (j, x) -> Perfil.abrir(j)))
			.then(literal("volver").executes(c -> con(c, (j, x) -> Perfil.volver(j))))
			.then(literal("vistos").executes(c -> con(c, (j, x) -> Buzon.vistos(j.getUUID()))))
			.then(literal("ivy").executes(c -> con(c, (j, x) -> Perfil.ivy(j))))
			.then(literal("mapa").executes(c -> con(c, (j, x) -> Perfil.mapa(j))))
			.then(literal("silencio").executes(c -> con(c, (j, x) -> Perfil.silencio(j))))
			.then(literal("aviso").then(argument("cual", StringArgumentType.word()).executes(c -> con(c, (j, x) -> Perfil.aviso(j, StringArgumentType.getString(x, "cual"), false)))
				.then(literal("discord").executes(c -> con(c, (j, x) -> Perfil.aviso(j, StringArgumentType.getString(x, "cual"), true))))))
			.then(literal("viajar").executes(c -> con(c, (j, x) -> Perfil.viajar(j))))
			.then(literal("misiones").executes(c -> con(c, (j, x) -> MenuMisiones.libreta(j))))
			.then(literal("semana").executes(c -> con(c, (j, x) -> MenuPerfil.semana(j))))
			.then(literal("progresos").executes(c -> con(c, (j, x) -> MenuPerfil.progresos(j))))
			.then(literal("coleccion").executes(c -> con(c, (j, x) -> MenuColeccion.abrir(j))))
			.then(literal("trofeos").executes(c -> con(c, (j, x) -> MenuColeccion.trofeos(j, null))));
		for (Coleccion.Apartado a : Coleccion.Apartado.values()) {
			perfil.then(literal(a.name().toLowerCase()).executes(c -> con(c, (j, x) -> MenuColeccion.abrir(j, a))));
		}
		for (String p : Perfil.pestanas()) {
			perfil.then(literal(p).executes(c -> con(c, (j, x) -> Perfil.abrir(j, p))));
		}
		d.register(perfil);
		d.register(literal("rango").executes(c -> con(c, (j, x) -> Rango.abrir(j))));
		d.register(
			literal("sebusca").executes(c -> con(c, (j, x) -> MenuSeBusca.abrir(j)))
				.then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> {
					UUID id = pedido(j, x);
					if (id != null) {
						MenuSeBusca.abrir(j, id);
					}
				})))
		);
		// Con teclado está la F: solo le hace falta, y solo le sale, a quien juega en Bedrock.
		d.register(literal("mano").requires(c -> c.getPlayer() == null || Bedrock.es(c.getPlayer())).executes(c -> con(c, (j, x) -> Luz.cambiarDeMano(j))));
		d.register(literal("java").requires(c -> c.getPlayer() == null || Bedrock.es(c.getPlayer())).executes(c -> con(c, (j, x) -> Cuentas.java(j))));
		d.register(
			literal("calvomatica")
				.executes(c -> con(c, (j, x) -> Calvomatica.ir(j, Premios.Capsula.CLASICA)))
				.then(literal("tirar").executes(c -> con(c, (j, x) -> Calvomatica.tirar(j))))
				.then(literal("aura").then(argument("cual", StringArgumentType.word()).executes(c -> con(c, Comandos::aura))))
		);
		d.register(
			literal("casino")
				.executes(c -> enCiudad(c, Suerte::ir))
				.then(literal("girar").executes(c -> desdeCasa(c, (j, x) -> Suerte.girar(j))))
				.then(literal("jugar").executes(c -> desdeCasa(c, (j, x) -> Suerte.jugar(j))))
				.then(literal("megaloot").executes(c -> desdeCasa(c, (j, x) -> Megaloot.jugar(j))))
				.then(literal("veta").executes(c -> desdeCasa(c, (j, x) -> Veta.jugar(j))))
				.then(literal("caida").executes(c -> desdeCasa(c, (j, x) -> Caida.jugar(j))))
		);
		// El nombre de antes.
		d.register(
			literal("suerte")
				.executes(c -> enCiudad(c, Suerte::ir))
				.then(literal("girar").executes(c -> desdeCasa(c, (j, x) -> Suerte.girar(j))))
				.then(literal("jugar").executes(c -> desdeCasa(c, (j, x) -> Suerte.jugar(j))))
		);
		d.register(
			literal("fiesta")
				.executes(c -> enCiudad(c, Fiesta::ir))
				.then(literal("pase").executes(c -> desdeCasa(c, (j, x) -> Fiesta.pase(j))))
				.then(opcion("bebida", Fiesta::beber))
				.then(opcion("votar", Fiesta::votar))
				.then(opcion("bailar", Baile::empezar))
				.then(opcion("marcas", Baile::marcas))
		);
		d.register(
			SeCompra.ordenes(literal("mercado"))
				.executes(c -> enCiudad(c, j -> Mostrador.guiar(j, "mercado")))
				.then(literal("precio").then(argument("monedas", StringArgumentType.greedyString()).executes(c -> desdeCasa(c, (j, x) -> Puestos.poner(j, StringArgumentType.getString(x, "monedas"))))))
		);
		d.register(Comida.ordenes(literal("comida")).executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Comida.CLAVE))));
		d.register(literal("arsenal").executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Arsenal.CLAVE))));
		d.register(Instrumentos.ordenes(literal("instrumentos")).executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Instrumentos.CLAVE))));
		d.register(literal("bazar").executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Bazar.CLAVE))));
		d.register(literal("sastreria").executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Sastreria.CLAVE)))); // Con tilde también vale: ver Ordenes.corregir.
		d.register(literal("armeria").executes(c -> enCiudad(c, j -> Mostrador.guiar(j, Armeria.CLAVE))));
		d.register(
			literal("inmobiliaria")
				.executes(c -> enCiudad(c, j -> Mostrador.guiar(j, "inmobiliaria")))
				.then(literal("ver").then(numero().executes(c -> desdeCasa(c, (j, x) -> MenuInmobiliaria.ver(j, cual(x))))))
				.then(
					literal("vender").then(
						numero().executes(c -> desdeCasa(c, (j, x) -> Ventanas.vender(j, cual(x), null)))
							.then(argument("monedas", StringArgumentType.greedyString()).executes(c -> desdeCasa(c, (j, x) -> Inmobiliaria.poner(j, cual(x), StringArgumentType.getString(x, "monedas")))))
					)
				)
				.then(literal("retirar").then(numero().executes(c -> desdeCasa(c, (j, x) -> Inmobiliaria.retirar(j, cual(x))))))
		);
		d.register(
			literal("baul") // Con tilde también vale: ver Ordenes.corregir.
				.executes(c -> desdeCasa(c, (j, x) -> Baul.abrir(j)))
				.then(literal("guardar").executes(c -> desdeCasa(c, (j, x) -> Baul.guardar(j))))
				.then(
					literal("ampliar").executes(c -> con(c, (j, x) -> Baul.ampliacion(j)))
						.then(argument("huecos", IntegerArgumentType.integer(1)).executes(c -> con(c, (j, x) -> Baul.ampliar(j, IntegerArgumentType.getInteger(x, "huecos")))))
				)
		);
		d.register(literal("mochila").executes(c -> con(c, (j, x) -> Mochila.abrir(j))));
		d.register(
			literal("paquetes")
				.executes(c -> desdeCasa(c, (j, x) -> Paqueteria.abrir(j)))
				.then(literal("recoger").executes(c -> desdeCasa(c, (j, x) -> Paqueteria.recoger(j))))
				.then(
					literal("enviar").executes(c -> desdeCasa(c, (j, x) -> Paqueteria.destinatario(j, "", null)))
						.then(argument("jugador", StringArgumentType.greedyString()).suggests(NOMBRES).executes(c -> desdeCasa(c, (j, x) -> Paqueteria.preparar(j, StringArgumentType.getString(x, "jugador")))))
				)
				.then(
					literal("envios").executes(c -> desdeCasa(c, (j, x) -> Paqueteria.envios(j, 1)))
						.then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> desdeCasa(c, (j, x) -> Paqueteria.envios(j, IntegerArgumentType.getInteger(x, "pagina")))))
				)
				.then(literal("ver").then(argument("numero", IntegerArgumentType.integer(1)).executes(c -> desdeCasa(c, (j, x) -> Paqueteria.ver(j, IntegerArgumentType.getInteger(x, "numero"))))))
				.then(literal("mision").executes(c -> desdeCasa(c, (j, x) -> Paqueteria.mision(j))))
				.then(literal("recuperar").then(argument("numero", IntegerArgumentType.integer(1)).executes(c -> desdeCasa(c, (j, x) -> Paqueteria.recuperar(j, IntegerArgumentType.getInteger(x, "numero"), false)))
					.then(literal("confirmar").executes(c -> desdeCasa(c, (j, x) -> Paqueteria.recuperar(j, IntegerArgumentType.getInteger(x, "numero"), true))))))
		);
		d.register(
			literal("amigos")
				.executes(c -> con(c, (j, x) -> Ventanas.amigo(j)))
				.then(literal("añadir").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, true)))
					.then(argument("ventana", IntegerArgumentType.integer(0)).executes(c -> con(c, (j, x) -> amigo(j, x, true))))))
				.then(literal("quitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, Comandos::preguntarAmigo))
					.then(argument("ventana", IntegerArgumentType.integer(0)).executes(c -> con(c, Comandos::preguntarAmigo))
						.then(literal("confirmar").executes(c -> con(c, (j, x) -> amigo(j, x, false)))))))
				.then(literal("mapa").executes(c -> con(c, (j, x) -> enElMapa(j))))
				.then(literal("sitio").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, Comandos::sitioDeAmigo))))
				// Lo que en Java se hace desde el mapa.
				.then(literal("ver").requires(c -> c.getPlayer() == null || Bedrock.es(c.getPlayer())).then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> {
					UUID id = pedido(j, x);
					if (id != null) {
						Amigos.ficha(j, id, "");
					}
				}))))
				.then(literal("ubicacion").requires(c -> c.getPlayer() == null || Bedrock.es(c.getPlayer())).executes(c -> con(c, (j, x) -> j.sendSystemMessage(Texto.aviso("&f" + Amigos.enviarDonde(j, null) + ".")))))
		);
		d.register(
			literal("ampliacion").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(c -> ampliacion(c.getSource()))
				.then(literal("aceptar").executes(c -> aceptarAmpliacion(c.getSource())))
		);
		d.register(literal("creativo").executes(c -> desdeCasa(c, (j, x) -> Obra.alternar(j))));
		d.register(
			literal("vincular")
				.executes(c -> con(c, (j, x) -> Cuentas.abrir(j)))
				.then(literal("separar").executes(c -> con(c, (j, x) -> Cuentas.preguntarSeparar(j))).then(literal("confirmar").executes(c -> con(c, (j, x) -> Cuentas.separar(j)))))
				.then(
					argument("codigo", StringArgumentType.word()).executes(c -> con(c, (j, x) -> Cuentas.codigo(j, StringArgumentType.getString(x, "codigo"), false)))
						.then(literal("confirmar").executes(c -> con(c, (j, x) -> Cuentas.codigo(j, StringArgumentType.getString(x, "codigo"), true))))
				)
		);
		var avisos = literal("avisos").executes(c -> con(c, (j, x) -> Vinculos.abrir(j)));
		for (Vinculos.Aviso a : Vinculos.Aviso.values()) {
			avisos.then(literal(a.clave()).executes(c -> con(c, (j, x) -> Vinculos.cambiar(j, a))));
		}
		d.register(
			literal("discord")
				.executes(c -> con(c, (j, x) -> Vinculos.abrir(j)))
				.then(literal("vincular").executes(c -> con(c, (j, x) -> Vinculos.vincular(j))))
				.then(avisos)
				.then(literal("probar").executes(c -> con(c, (j, x) -> Vinculos.probar(j))))
				.then(literal("desvincular").executes(c -> con(c, (j, x) -> Vinculos.preguntarDesvincular(j))).then(literal("confirmar").executes(c -> con(c, (j, x) -> Vinculos.desvincular(j)))))
		);
		d.register(literal("calvas").executes(c -> con(c, (j, x) -> Ventanas.calvas(j))));

		var parcela = d.register(
			literal("parcela")
				.executes(c -> desdeCasa(c, (j, x) -> miParcela(j)))
				.then(literal("lista").executes(c -> con(c, (j, x) -> Ventanas.parcelas(j))))
				.then(literal("libres").executes(c -> con(c, (j, x) -> Ventanas.libres(j))))
				.then(literal("ambiente").executes(c -> con(c, (j, x) -> Ambientes.abrir(j, null))).then(argument("cual", StringArgumentType.word()).executes(c -> con(c, (j, x) -> Ambientes.ver(j, StringArgumentType.getString(x, "cual"), null)))
					.then(argument("que", StringArgumentType.word()).executes(c -> con(c, (j, x) -> Ambientes.ver(j, StringArgumentType.getString(x, "cual"), StringArgumentType.getString(x, "que")))))))
				.then(literal("ir").then(numero().executes(c -> desdeCasa(c, Comandos::irA))))
				.then(literal("ver").then(numero().executes(c -> desdeCasa(c, Comandos::ver))))
				.then(literal("quedarme").then(numero().executes(c -> desdeCasa(c, (j, x) -> conseguir(j, cual(x))))))
				.then(literal("reclamar").then(numero().executes(c -> desdeCasa(c, (j, x) -> conseguir(j, cual(x))))))
				.then(literal("info").executes(c -> con(c, (j, x) -> info(j))))
				.then(literal("opciones").then(numero().executes(c -> con(c, (j, x) -> {
					if (Parcelas.de(j.getUUID()).contains(cual(x))) {
						Ventanas.parcela(j, cual(x));
					}
				}))))
				.then(literal("visitar").then(numero().executes(c -> desdeCasa(c, Comandos::ver))).then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> desdeCasa(c, Comandos::visitar))))
				.then(pasear())
				.then(literal("gusta").then(numero().executes(c -> con(c, (j, x) -> Paseo.gustar(j, cual(x), true))).then(literal("quitar").executes(c -> con(c, (j, x) -> Paseo.gustar(j, cual(x), false))))))
				.then(
					literal("amigo")
						.executes(c -> con(c, (j, x) -> Ventanas.amigo(j)))
						.then(literal("añadir").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, (j, x) -> amigo(j, x, true)))))
						.then(literal("quitar").then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> con(c, Comandos::preguntarAmigo))))
				)
				.then(
					literal("restaurar")
						.then(
							numero().executes(c -> con(c, (j, x) -> MenuRestaurar.pedir(j, cual(x), 0)))
								.then(literal("continuar").executes(c -> con(c, (j, x) -> MenuRestaurar.pedir(j, cual(x), 1))))
								.then(literal("confirmar").executes(c -> con(c, (j, x) -> MenuRestaurar.pedir(j, cual(x), 2))))
						)
				)
				.then(
					literal("dejar")
						.then(numero().executes(c -> con(c, (j, x) -> dejar(j, cual(x), false))).then(literal("confirmar").executes(c -> con(c, (j, x) -> dejar(j, cual(x), true)))))
				)
				.then(
					literal("admin").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
						.then(
							literal("liberar")
								.then(
									numero().executes(c -> Administracion.pedirLiberar(c.getSource(), cual(c)))
										.then(literal("confirmar").executes(c -> liberar(c.getSource(), IntegerArgumentType.getInteger(c, "numero"))))
								)
						)
						.then(literal("info").then(numero().executes(c -> Administracion.consultar(c.getSource(), cual(c)))))
						.then(
							literal("asignar")
								.then(numero().then(argument("jugador", StringArgumentType.word()).suggests(NOMBRES).executes(c -> Administracion.asignar(c.getSource(), cual(c), StringArgumentType.getString(c, "jugador")))))
						)
				)
		);
		if (FabricLoader.getInstance().isModLoaded("emotecraft")) {
			gestos(d);
		}
		if (FabricLoader.getInstance().isModLoaded("audioplayer")) {
			musica(d);
		}
		Juegos.comandos(d);
		Concurso.comandos(d);
		Caza.comandos(d);
		Tesoros.comandos(d);
		Rumores.comandos(d);
		Administracion.registrar(d);
		d.register(literal("p").executes(c -> desdeCasa(c, (j, x) -> miParcela(j))).redirect(parcela));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> pasear() {
		var l = literal("pasear").executes(c -> desdeCasa(c, (j, x) -> MenuPaseo.abrir(j))).then(literal("siguiente").executes(c -> desdeCasa(c, (j, x) -> Paseo.siguiente(j))));
		for (Paseo.Clase cual : Paseo.Clase.values()) {
			l.then(literal(cual.clave()).executes(c -> desdeCasa(c, (j, x) -> Paseo.empezar(j, cual))));
		}
		return l;
	}

	private static void gestos(CommandDispatcher<CommandSourceStack> d) {
		var g = literal("gestos").executes(c -> con(c, (j, x) -> Gestos.abrir(j))).then(literal("parar").executes(c -> con(c, (j, x) -> Gestos.parar(j))));
		for (Gestos.Gesto cual : Gestos.Gesto.values()) {
			g.then(literal(cual.clave()).executes(c -> con(c, (j, x) -> Gestos.hacer(j, cual))));
		}
		d.register(g);
	}

	private static void musica(CommandDispatcher<CommandSourceStack> d) {
		d.register(
			literal("musica")
				.executes(c -> con(c, (j, x) -> MenuMusica.abrir(j)))
				.then(literal("mias").executes(c -> con(c, (j, x) -> MenuMusica.mias(j, 1))).then(argument("pagina", IntegerArgumentType.integer(1)).executes(c -> con(c, (j, x) -> MenuMusica.mias(j, IntegerArgumentType.getInteger(x, "pagina"))))))
				.then(literal("subir").executes(c -> con(c, (j, x) -> MenuMusica.subir(j))))
				.then(literal("subida").executes(c -> con(c, (j, x) -> MenuMusica.subida(j))))
				.then(literal("borrar").executes(c -> con(c, (j, x) -> MenuMusica.borrar(j, false))).then(literal("confirmar").executes(c -> con(c, (j, x) -> MenuMusica.borrar(j, true)))))
				.then(literal("eliminar").executes(c -> con(c, (j, x) -> MenuMusica.eliminar(j))).then(
					argument("cancion", StringArgumentType.word()).executes(c -> con(c, (j, x) -> MenuMusica.eliminar(j, StringArgumentType.getString(x, "cancion"), false)))
						.then(literal("confirmar").executes(c -> con(c, (j, x) -> MenuMusica.eliminar(j, StringArgumentType.getString(x, "cancion"), true))))
				))
				.then(literal("grabar").then(argument("cancion", StringArgumentType.word()).executes(c -> con(c, (j, x) -> MenuMusica.grabar(j, StringArgumentType.getString(x, "cancion"))))))
		);
	}

	static ServerLevel ciudad() {
		return CalvosCraft.servidor().overworld();
	}

	static void ir(ServerPlayer j, Plano.Parcela p) {
		BlockPos e = p.entrada();
		j.teleportTo(ciudad(), e.getX() + 0.5, e.getY(), e.getZ() + 0.5, Set.of(), 180, 0, true);
		Paseo.llega(j, p);
	}

	/** A la parcela; si hay varias, a elegir; si no hay ninguna, se da la primera. */
	public static void miParcela(ServerPlayer j) {
		List<Plano.Parcela> mias = Parcelas.de(j.getUUID());
		if (mias.isEmpty()) {
			conseguir(j, null);
		} else if (mias.size() == 1) {
			ir(j, mias.getFirst());
			j.sendSystemMessage(Texto.de("&aEstás en tu parcela, la número &e" + mias.getFirst().id()), true);
		} else {
			Ventanas.parcelas(j);
		}
	}

	private static void irA(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		Plano.Parcela p = cual(c);
		if (Parcelas.puede(p.id(), j.getUUID())) {
			ir(j, p);
		}
	}

	/** De visita a una libre, para decidir. */
	private static void ver(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		visitar(j, cual(c));
	}

	static void visitar(ServerPlayer j, Plano.Parcela p) {
		if (!Obras.disponible(p)) {
			j.sendSystemMessage(Texto.aviso("&fLa parcela " + p.id() + " todavía no está construida."));
			return;
		}
		ir(j, p);
		j.sendSystemMessage(Texto.de(Parcelas.de(j.getUUID()).contains(p) ? "&aEstás en tu parcela, la número &e" + p.id() : Parcelas.libre(p) ? "&fParcela &e" + p.id() + "&f. Abre el baúl morado para reclamarla" : Inmobiliaria.precio(p) > 0 ? "&fEsta parcela está en venta. Haz clic en la placa de su entrada"
			: (Concurso.laureadas().contains(p.id()) ? "&6Obra de la semana&f, de &e" : "&fEstás en la parcela de &e") + Parcelas.nombre(Parcelas.titulo(p.id()).dueno)), true);
	}

	/** @param elegida la que quiere, o null para darle la más céntrica del tamaño que le toca */
	private static void conseguir(ServerPlayer j, Plano.Parcela elegida) {
		Plano.Tamano t = Parcelas.siguiente(j.getUUID());
		Plano.Parcela p = elegida != null || t == null ? elegida : Parcelas.primeraLibre(t);
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&cNo quedan parcelas libres de ese tamaño. Avisa a un administrador."));
			return;
		}
		String pega = Parcelas.pega(j.getUUID(), p);
		if (pega != null || !Parcelas.pagar(j.getUUID(), p.tamano().precio, "Parcelas")) {
			j.sendSystemMessage(Texto.aviso(pega));
			return;
		}
		if (p.tamano().precio == 0) {
			Parcelas.apuntarReclamo(j.getUUID());
		}
		dar(j, p);
		ir(j, p);
		Compras.sonar(j, true);
	}

	private static void dar(ServerPlayer j, Plano.Parcela p) {
		String nombre = j.getGameProfile().name();
		Parcelas.recordar(j.getUUID(), nombre);
		Parcelas.asignar(p, j.getUUID());
		Entradas.escribir(ciudad(), p, nombre);
		j.sendSystemMessage(
			Texto.aviso("&a¡Esta parcela " + p.tamano().nombre + " es tuya! &fDentro construyes en &amodo creativo&f. Vuelve con &e/parcela &fy añade a tus amigos con &e/amigos")
		);
		Discord.ivy("🏠 **" + nombre + "** ha reclamado una parcela " + p.tamano().nombre);
	}

	static void enviar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID escrito = pedido(j, c), id = escrito == null ? null : Cuentas.titular(escrito);
		int n = IntegerArgumentType.getInteger(c, "cuantas");
		if (id == null) {
			return;
		}
		if (id.equals(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&fNo puedes enviarte monedas a ti. Escribe el nombre de otro jugador."));
			return;
		}
		boolean puede = Antiguedad.cumple(j.getUUID()), suya = Antiguedad.cumple(id);
		if (!puede || !suya) {
			j.sendSystemMessage(Texto.aviso(
				(puede ? "" : "&fTodavía no puedes enviar monedas. Podrás hacerlo &e" + Antiguedad.plazo(j.getUUID(), true) + "&f." + (suya ? "" : " "))
					+ (suya ? "" : "&f" + Parcelas.nombre(id) + (puede ? " todavía no puede recibir monedas" : " tampoco puede recibirlas") + ". Podrá hacerlo &e" + Antiguedad.plazo(id, false) + "&f.")
			));
			return;
		}
		int hoy = Parcelas.enviadoHoy(j.getUUID());
		if (hoy + n > ENVIAR_AL_DIA) {
			j.sendSystemMessage(Texto.aviso(hoy >= ENVIAR_AL_DIA ? "&fHoy ya no puedes enviar más monedas." : "&fHoy puedes enviar hasta &e¤" + (ENVIAR_AL_DIA - hoy) + " más&f."));
			return;
		}
		int suyas = RECIBIR_AL_DIA - Parcelas.recibidoHoy(id);
		if (n > suyas) {
			j.sendSystemMessage(Texto.aviso("&f" + Parcelas.nombre(id) + (suyas <= 0 ? " ya no puede recibir más monedas hoy." : " puede recibir hasta &e¤" + suyas + " &fhoy.")));
			return;
		}
		String impide = Traspasos.impide(j.getUUID(), n);
		if (impide != null) {
			j.sendSystemMessage(Texto.aviso("&f" + impide + Traspasos.explicacion()));
			return;
		}
		if (!Parcelas.pagar(j.getUUID(), n, null)) {
			Compras.decirFaltan(j, n);
			return;
		}
		Parcelas.apuntarEnvio(j.getUUID(), id, n);
		Traspasos.sale(j.getUUID(), n);
		Traspasos.entra(id, n);
		ingresar(id, n, j.getGameProfile().name());
		j.sendSystemMessage(Texto.aviso("&fHas enviado &e¤" + n + " &fa " + Parcelas.nombre(id)));
	}

	static void ingresar(UUID id, int n, String quien) {
		Parcelas.cambiar(id, q -> q.monedas += n);
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (otro != null) {
			Notificaciones.decir(otro, Notificaciones.Tipo.VENTAS, Texto.aviso("&f" + quien + " te ha enviado &e¤" + n));
		}
		Buzon.dejar(id, "monedas", quien + " te ha enviado monedas", "¤" + Texto.numero(n), "/monedas");
	}

	/** Cuántas monedas se han ganado y gastado esa semana, y en qué: si se ganan muchas más de las que se gastan, dejan de valer. */
	private static int semana(CommandContext<CommandSourceStack> c, int hace) {
		String titulo = "Monedas " + (hace == 0 ? "de esta semana" : hace == 1 ? "de la semana pasada" : "de hace " + hace + " semanas");
		// De más atrás no se sabe quién jugaba.
		String texto = Cesta.resumen(titulo, Parcelas.semana(hace), hace > 1 ? new int[0] : Parcelas.saldos(Economia.semana() - 7L * hace));
		c.getSource().sendSuccess(() -> Texto.aviso(texto), false);
		return 1;
	}

	private static int regalar(CommandContext<CommandSourceStack> c) {
		UUID id = Administracion.conMonedas(c.getSource(), StringArgumentType.getString(c, "jugador"));
		if (id == null) {
			return 0;
		}
		int n = IntegerArgumentType.getInteger(c, "cuantas");
		Parcelas.anotar("Entregadas por administradores", n);
		ingresar(id, n, "El servidor");
		c.getSource().sendSuccess(() -> Texto.aviso("&a¤" + n + " para " + Parcelas.nombre(id)), true);
		return 1;
	}

	private static void aura(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String cual = StringArgumentType.getString(c, "cual");
		if (cual.equals("ninguna")) {
			Parcelas.cambiar(j.getUUID(), q -> q.aura = null);
			j.sendSystemMessage(Texto.de("&7Aura desactivada"), true);
		} else if (Parcelas.cuenta(j.getUUID()).auras.contains(cual)) {
			Parcelas.cambiar(j.getUUID(), q -> q.aura = cual);
			j.sendSystemMessage(Texto.de("&aAura activada: &f" + Premios.aura(cual).nombre()), true);
		}
	}

	private static void info(ServerPlayer j) {
		Plano.Parcela p = j.level().dimension() == Level.OVERWORLD ? Plano.parcelaEn(j.getBlockX(), j.getBlockZ()) : null;
		if (p == null) {
			j.sendSystemMessage(Texto.aviso("&7No estás en ninguna parcela."));
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		String amigos = t == null || t.amigos.isEmpty() ? "ninguno" : String.join(", ", t.amigos.stream().map(Parcelas::nombre).sorted().toList());
		j.sendSystemMessage(Texto.aviso(t == null ? "&fParcela &e" + p.id() + "&f: &alibre" : "&fParcela &e" + p.id() + "&f de &6" + Parcelas.nombre(t.dueno) + "&f. Amigos: &7" + amigos));
	}

	private static UUID pedido(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String nombre = StringArgumentType.getString(c, "jugador");
		UUID id = Parcelas.buscar(nombre);
		if (id == null) {
			boolean parcela = nombre.matches("\\d+");
			j.sendSystemMessage(parcela ? Texto.aviso("&cNo existe la parcela " + nombre + ". ").append(Texto.boton("&e[Ver mis parcelas]", "/parcela lista", "&7Abre la lista de tus parcelas"))
				: Texto.aviso("&c" + Parcelas.ausente(nombre)));
		}
		return id;
	}

	private static void visitar(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = pedido(j, c);
		if (id == null) {
			return;
		}
		List<Plano.Parcela> suyas = Parcelas.de(id);
		if (suyas.isEmpty()) {
			j.sendSystemMessage(Texto.aviso("&c" + Parcelas.nombre(id) + " no tiene parcela."));
		} else {
			ir(j, suyas.getLast());
		}
	}

	/** Un clic sin querer o un nombre mal escrito no le quitan el permiso a nadie. */
	private static void preguntarAmigo(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		String n = StringArgumentType.getString(c, "jugador");
		int ventana = ventana(c, 0);
		Administracion.confirmar(
			j, "¿Seguro que quieres quitar a " + n + "?", "&fYa no podrá construir ni abrir cofres en tus parcelas y en tus bases.", "No, mantener el permiso", "&cSí, quitarlo",
			"/amigos quitar " + n + " " + ventana + " confirmar", ventana == 0 ? "/amigos" : "/parcela opciones " + ventana
		);
	}

	/** En qué ventana se ha pulsado: el número de una parcela o, con un 0, la de los amigos. */
	private static int ventana(CommandContext<CommandSourceStack> c, int si) {
		return c.getNodes().stream().anyMatch(n -> n.getNode().getName().equals("ventana")) ? IntegerArgumentType.getInteger(c, "ventana") : si;
	}

	/** @param c el nombre y, si se ha pulsado en una ventana, cuál es */
	private static void amigo(ServerPlayer j, CommandContext<CommandSourceStack> c, boolean poner) {
		UUID id = pedido(j, c);
		if (id == null) {
			return;
		}
		j.sendSystemMessage(Texto.aviso(poner ? Amigos.anadir(j, id) : Amigos.quitar(j, id)));
		// Desde una ventana, se vuelve a ella con la lista al día: la de esa parcela o, con un 0, la de los amigos.
		int ventana = ventana(c, -1);
		if (ventana == 0) {
			Ventanas.amigo(j);
		} else if (ventana > 0) {
			Parcelas.de(j.getUUID()).stream().filter(p -> p.id() == ventana).findFirst().ifPresent(p -> Ventanas.parcela(j, p));
		}
	}

	private static void sitioDeAmigo(ServerPlayer j, CommandContext<CommandSourceStack> c) {
		UUID id = pedido(j, c);
		if (id != null) {
			Amigos.guiar(j, id);
		}
	}

	private static void enElMapa(ServerPlayer j) {
		boolean oculto = !Amigos.oculto(j);
		Amigos.ocultar(j, oculto);
		j.sendSystemMessage(Texto.aviso(oculto ? "&eTus amigos ya no te ven en el mapa, ni tú a ellos. &fPara volver a aparecer, escribe &e/amigos mapa" : "&aTus amigos vuelven a verte en el mapa, y tú a ellos."));
	}

	private static void dejar(ServerPlayer j, Plano.Parcela p, boolean seguro) {
		if (!Parcelas.de(j.getUUID()).contains(p)) {
			j.sendSystemMessage(Texto.aviso("&cEsa parcela no es tuya. ").append(Texto.boton("&e[Ver mis parcelas]", "/parcela lista", "&7Abre la lista de tus parcelas")));
			return;
		}
		if (!seguro) {
			Ventanas.dejar(j, p);
			return;
		}
		if (!Parcelas.titulo(p.id()).creativa) {
			Mudanza.hacer(j, p);
		}
		Vaciado.encolar(p);
		Parcelas.liberar(p);
		j.sendSystemMessage(Texto.aviso("&eHas dejado la parcela " + p.id() + ". Estamos retirando su contenido."));
	}

	/** Cómo va la ampliación de la ciudad y, si está parada, qué hay en su sitio. */
	private static int ampliacion(CommandSourceStack fuente) {
		fuente.sendSuccess(() -> Texto.aviso("&f" + Obras.estado()), false);
		List<String> estorbos = Obras.estorbos();
		estorbos.stream().limit(12).forEach(e -> fuente.sendSuccess(() -> Texto.de("&7" + e), false));
		if (!estorbos.isEmpty()) {
			fuente.sendSuccess(() -> Texto.de("&fRetira esas construcciones y reinicia el servidor. Para construir encima, escribe &e/ampliacion aceptar&f: se guardará antes una copia de esa zona."), false);
		}
		return 1;
	}

	private static int aceptarAmpliacion(CommandSourceStack fuente) {
		if (!Obras.aceptar(fuente.getServer().overworld())) {
			fuente.sendFailure(Texto.de("&cNo hay nada que aceptar. " + Obras.estado()));
			return 0;
		}
		fuente.sendSuccess(() -> Texto.aviso("&aEmpieza la obra de ampliación de la ciudad."), true);
		return 1;
	}

	static int liberar(CommandSourceStack fuente, int numero) {
		Plano.Parcela p = Plano.PARCELAS.get(numero - 1);
		if (Parcelas.titulo(numero) == null) {
			fuente.sendFailure(Texto.de("&cLa parcela " + numero + " ya está libre."));
			return 0;
		}
		Vaciado.encolar(p);
		Parcelas.liberar(p);
		fuente.sendSuccess(() -> Texto.aviso("&aParcela " + numero + " liberada. Estamos retirando su contenido."), true);
		return 1;
	}
}
