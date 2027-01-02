package gg.calvos.craft.juego;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.Marca;
import gg.calvos.craft.PaqueteRecursos;
import gg.calvos.craft.ciudad.Entierro;
import gg.calvos.craft.ciudad.Lugares;
import gg.calvos.craft.ciudad.Postes;
import gg.calvos.craft.ciudad.Vecinos;
import gg.calvos.craft.red.GuiaPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * La línea de arriba de la pantalla que dice qué toca ahora, cuánto falta y hacia dónde ir. Es una sola: la misión en marcha,
 * el vecino que se busca desde la libreta o el plan del pasaporte que se ha pedido (ver Recorrido).
 */
public final class Seguimiento {
	private static final int CADA = 4;
	/** Lo que se queda a la vista cuando cambia algo. */
	private static final int RATO = 8 * 20;
	private static final int BUSCAR = 3 * 60 * 20;
	/** Un puesto de la plaza se señala más tiempo, y al llegar se queda un rato. */
	private static final int PUESTO = 7 * 60 * 20;
	static final double LLEGA = 5;
	private static final double BRILLA = 40;
	private static final FontDescription RUMBO = new FontDescription.Resource(Identifier.fromNamespaceAndPath(CalvosCraft.ID, "rumbo"));
	/** Para quien juega sin los dibujos propios. */
	private static final String[] FLECHAS = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};

	/** Cómo se quiere ver: cuando cambia o hay que ir a algún sitio, siempre o nunca. */
	static final int SOLO = 0, SIEMPRE = 1, NUNCA = 2;

	/** En {@link Parcelas.Cuenta#guia}, mientras quien acaba de llegar no conoce a Ivy ni ha preferido ir por libre. */
	static final int ESTRENO = 1 << 5;
	/** Lo que se busca con {@code /globo}, {@code /caza} y {@code /tesoro}, que no son vecinos. */
	static final String GLOBO = "globo", CAZA = "caza", TESORO = "tesoro";
	/** El sitio del mapa que le ha enviado un amigo, para quien no lleva el mapa (ver Amigos). */
	private static final String SITIO = "sitio";
	/** Delante de la clave de un lugar de {@link Descubre}. */
	private static final String LUGAR = "lugar:";
	/** Delante del poste de viaje que se busca. */
	private static final String POSTE = "poste:";

	/** @param sitio adónde hay que ir, o null; @param icono el suyo en el minimapa (Indicacion); @param marca si conviene señalar el lugar con destellos */
	record Meta(String clave, String texto, Vec3 sitio, String icono, float lleno, BossEvent.BossBarColor color, boolean marca) {
	}

	/** Adónde lleva la flecha. @param exacto si puede saber el punto; si no, solo hacia dónde queda; @param amigo si es uno de ellos, quién */
	record Destino(Vec3 sitio, boolean exacto, UUID amigo) {
	}

	private static final class Linea {
		ServerBossEvent barra;
		String clave = "";
		int hasta;
		String busca;
		int buscaHasta;
		/** Si es quien atiende un puesto: solo se quita al hablar con él, al poco de llegar, al repetir el comando o cuando caduca. */
		boolean puesto, llegado;
		String dice;
		String sitio;
		ResourceKey<Level> mundo;
		Vec3 donde;
		/** Si lo que busca es un amigo: la flecha va con él. */
		UUID amigo;
		GuiaPayload mapa = GuiaPayload.NADA;
		Destino destino;
	}

	private static final Map<UUID, Linea> LINEAS = new HashMap<>();

	private Seguimiento() {
	}

	private static Linea linea(ServerPlayer j) {
		return LINEAS.computeIfAbsent(j.getUUID(), k -> new Linea());
	}

	private static int ahora() {
		return CalvosCraft.servidor().getTickCount();
	}

	/** Lo que busca está fuera de la ciudad. */
	private static boolean fuera(Linea l) {
		return GLOBO.equals(l.busca) || CAZA.equals(l.busca) || TESORO.equals(l.busca) || SITIO.equals(l.busca);
	}

	/** Algo ha cambiado: se enseña un rato, y deja de señalar a quien se buscara. */
	static void avisar(ServerPlayer j) {
		Linea l = linea(j);
		l.hasta = ahora() + RATO;
		l.busca = l.puesto || fuera(l) || deLugar(l) || dePoste(l) ? l.busca : null;
	}

	static void buscar(ServerPlayer j, String vecino) {
		Linea l = linea(j);
		l.busca = vecino;
		l.buscaHasta = fuera(l) ? Integer.MAX_VALUE : ahora() + BUSCAR;
		l.puesto = l.llegado = false;
	}

	/** Señala un punto cualquiera hasta que llega o, si ya se le estaba señalando el mismo, deja de hacerlo. */
	static void sitio(ServerPlayer j, String nombre, ResourceKey<Level> mundo, BlockPos p) {
		Linea l = linea(j);
		Vec3 donde = Vec3.atCenterOf(p);
		boolean mismo = SITIO.equals(l.busca) && donde.equals(l.donde) && l.mundo == mundo;
		olvidar(l);
		if (!mismo) {
			l.busca = SITIO;
			l.sitio = nombre;
			l.mundo = mundo;
			l.donde = donde;
		}
	}

	/** La flecha lleva hasta ese amigo, aunque se mueva. */
	static void amigo(ServerPlayer j, UUID id, ServerPlayer q) {
		Linea l = linea(j);
		olvidar(l);
		sitio(j, Parcelas.nombre(id), q.level().dimension(), q.blockPosition());
		l.amigo = id;
	}

	/** Lo que se le señala ahora, o null. */
	static Destino destino(ServerPlayer j) {
		return linea(j).destino;
	}

	private static boolean deLugar(Linea l) {
		return l.busca != null && l.busca.startsWith(LUGAR);
	}

	/** Señala uno de los lugares de {@link Descubre}. */
	static void lugar(ServerPlayer j, String clave) {
		Linea l = linea(j);
		olvidar(l);
		l.busca = LUGAR + clave;
		l.buscaHasta = ahora() + PUESTO;
	}

	/** El lugar que se le está señalando, o null. */
	static String lugar(ServerPlayer j) {
		Linea l = linea(j);
		return deLugar(l) ? l.busca.substring(LUGAR.length()) : null;
	}

	private static boolean dePoste(Linea l) {
		return l.busca != null && l.busca.startsWith(POSTE);
	}

	/** Señala ese poste de viaje hasta que llega. */
	static void poste(ServerPlayer j, String id) {
		Linea l = linea(j);
		olvidar(l);
		l.busca = POSTE + id;
		l.buscaHasta = ahora() + PUESTO;
	}

	/** El poste que se le está señalando, o null. */
	static String poste(ServerPlayer j) {
		Linea l = linea(j);
		return dePoste(l) ? l.busca.substring(POSTE.length()) : null;
	}

	/** Si ya señala algo de fuera de la ciudad. */
	static boolean ocupada(ServerPlayer j) {
		return fuera(linea(j));
	}

	/** Si lo que señala es ese sitio, puesto con {@link #sitio}. */
	static boolean senala(ServerPlayer j, BlockPos p) {
		Linea l = linea(j);
		return SITIO.equals(l.busca) && Vec3.atCenterOf(p).equals(l.donde);
	}

	static void dejar(ServerPlayer j) {
		olvidar(linea(j));
	}

	/** Señala a quien atiende un puesto o, si ya se le estaba señalando, deja de hacerlo. @param dice la línea de arriba, «&fAcude al &eMercado» @return si se le señala */
	static boolean puesto(ServerPlayer j, String vecino, String dice) {
		Linea l = linea(j);
		if (l.puesto && vecino.equals(l.busca)) {
			olvidar(l);
			return false;
		}
		l.busca = vecino;
		l.dice = dice;
		l.buscaHasta = ahora() + PUESTO;
		l.puesto = true;
		l.llegado = false;
		return true;
	}

	private static void olvidar(Linea l) {
		l.busca = null;
		l.amigo = null;
		l.puesto = l.llegado = false;
	}

	/** Ha hablado con ese vecino: ya no hay que buscarlo. @return si lo buscaba por su misión, y no por su tienda */
	public static boolean encontrado(ServerPlayer j, String vecino) {
		Linea l = linea(j);
		boolean mision = false;
		if (l.busca != null && l.busca.equals(vecino)) {
			mision = !l.puesto;
			olvidar(l);
		}
		return mision;
	}

	static void salir(UUID id) {
		Linea l = LINEAS.remove(id);
		if (l != null && l.barra != null) {
			l.barra.removeAllPlayers();
		}
	}

	/** Si acaba de llegar y aún no conoce a Ivy. */
	static boolean estrena(ServerPlayer j) {
		return (Parcelas.cuenta(j.getUUID()).guia & ESTRENO) != 0;
	}

	static void estrenar(ServerPlayer j) {
		Parcelas.cambiar(j.getUUID(), c -> c.guia = ESTRENO);
	}

	// --- Qué toca ----------------------------------------------------------------------------------------

	private static Meta meta(ServerPlayer j, Linea l) {
		UUID id = j.getUUID();
		if (Lance.de(j) != null && Misiones.activa(id) != null) { // Mientras dura una prueba, nada más: ni un rumor ni un sitio que buscara.
			return mision(j, Misiones.activa(id));
		}
		Meta prestada = Trompeta.linea(j);
		if (prestada != null) { // Tiene el tiempo contado: va antes que lo demás.
			return prestada;
		}
		if (GLOBO.equals(l.busca)) {
			Vec3 sitio = Carga.donde();
			if (Carga.queda() && (j.level().dimension() != Level.OVERWORLD || sitio.distanceToSqr(j.position()) > 100)) {
				return new Meta(GLOBO, "&fGlobo de carga", j.level().dimension() == Level.OVERWORLD ? sitio : null, GLOBO, 1, BossEvent.BossBarColor.YELLOW, false);
			}
			l.busca = null;
		}
		if (SITIO.equals(l.busca)) {
			if (l.amigo != null && Amigos.alcanzable(j, l.amigo)) { // Si deja de verse, se queda donde se le vio por última vez.
				l.donde = Vec3.atCenterOf(Amistades.conectado(l.amigo).blockPosition());
			}
			boolean aqui = j.level().dimension() == l.mundo;
			if (!aqui || Math.hypot(l.donde.x - j.getX(), l.donde.z - j.getZ()) > LLEGA) {
				return new Meta(SITIO, "&f" + l.sitio, aqui ? l.donde : null, Indicacion.PUNTO, 1, BossEvent.BossBarColor.WHITE, false);
			}
			l.busca = null;
		}
		if (CAZA.equals(l.busca)) {
			Caza.Rastro r = Caza.rastro(j);
			boolean aqui = j.level().dimension() == Level.OVERWORLD;
			// De cerca ya se ve la barra de la criatura.
			if (r != null && (!aqui || r.sitio().distanceToSqr(j.position()) > 40 * 40)) {
				return new Meta(CAZA, "&f" + r.especie().nombre, aqui ? r.sitio() : null, "busca", 1, BossEvent.BossBarColor.RED, false);
			}
			if (r == null) {
				l.busca = null;
			}
		}
		if (TESORO.equals(l.busca)) {
			Tesoros.Rastro r = Tesoros.rastro(j);
			if (r != null) {
				return new Meta(TESORO, "&fTesoro &8· &e" + r.minutos() + " min", j.level().dimension() == Level.OVERWORLD ? r.sitio() : null, TESORO, r.lleno(), BossEvent.BossBarColor.YELLOW, false);
			}
			l.busca = null;
		}
		if (l.puesto) {
			Vec3 sitio = Lugares.quien(l.busca);
			if (sitio == null || ahora() >= l.buscaHasta) {
				olvidar(l);
			} else if (Proteccion.ciudad(j)) {
				if (!l.llegado && sitio.distanceToSqr(j.position()) < LLEGA * LLEGA) {
					l.llegado = true;
					l.buscaHasta = Math.min(l.buscaHasta, ahora() + RATO);
				}
				return new Meta("puesto" + l.busca, l.dice, sitio, Indicacion.tienda(l.busca), 1, BossEvent.BossBarColor.WHITE, true);
			}
		} else if (deLugar(l)) {
			String clave = l.busca.substring(LUGAR.length());
			Descubre.Rumbo r = ahora() < l.buscaHasta ? Descubre.rumbo(j, clave) : null;
			// Si aún no lo conocía, al llegar decide Descubre qué se señala después.
			if (r == null || Proteccion.ciudad(j) && r.llegado() && Descubre.conoce(j, clave)) {
				olvidar(l);
			} else if (Proteccion.ciudad(j)) {
				return new Meta(l.busca, Descubre.acude(r.nombre()), r.sitio(), Indicacion.lugar(clave), 1, BossEvent.BossBarColor.WHITE, true);
			}
		} else if (dePoste(l)) {
			Postes.Poste p = ahora() < l.buscaHasta ? Postes.de(l.busca.substring(POSTE.length())) : null;
			if (p == null || Proteccion.ciudad(j) && Math.hypot(p.aX() - j.getX(), p.aZ() - j.getZ()) < LLEGA) {
				olvidar(l);
			} else if (Proteccion.ciudad(j)) {
				return new Meta(l.busca, "&fPoste de viaje &8· &e" + p.nombre(), new Vec3(p.aX(), p.y(), p.aZ()), "poste", 1, BossEvent.BossBarColor.WHITE, true);
			}
		} else if (l.busca != null) {
			Vec3 sitio = Lugares.quien(l.busca);
			if (sitio != null && ahora() < l.buscaHasta && Proteccion.ciudad(j) && sitio.distanceToSqr(j.position()) > 16) {
				return new Meta("busca" + l.busca, "&fBusca a &e" + Misiones.corto(l.busca), sitio, Indicacion.vecino(l.busca), 1, BossEvent.BossBarColor.WHITE, false);
			}
			l.busca = null;
		}
		Meta plan = Lance.espera(j) && Misiones.activa(id) != null ? null : Recorrido.linea(j);
		if (plan != null) {
			return plan;
		}
		String v = Misiones.activa(id);
		return v != null ? mision(j, v) : estrena(j) ? Recorrido.saludo() : null;
	}

	private static Meta mision(ServerPlayer j, String v) {
		UUID id = j.getUUID();
		Misiones.Capitulo c = Misiones.capitulo(id, v);
		Misiones.Paso p = Misiones.paso(id);
		String corto = Misiones.corto(v), cabeza = "&e" + c.titulo + " &8· &f";
		if (Misiones.estado(j, v) == Misiones.Estado.LISTA) {
			return new Meta(v + "lista", cabeza + "&aVuelve con " + corto, Lugares.quien(v), Indicacion.vecino(v), 1, BossEvent.BossBarColor.GREEN, false);
		}
		if (p == null) {
			for (Misiones.Entrega e : c.entrega) {
				int tiene = e.tiene(j);
				if (tiene < e.n) {
					return new Meta(v + e.que + tiene, cabeza + e.que + " &e" + tiene + " de " + e.n, null, null, tiene / (float) e.n, BossEvent.BossBarColor.YELLOW, false);
				}
			}
			return new Meta(v + "creativo", cabeza + "Sal del modo creativo para entregar", null, null, 1, BossEvent.BossBarColor.YELLOW, false);
		}
		if (Lance.ofrecida(j)) {
			return new Meta(v + "ofrecida", "&e" + corto + " &8· &fAcepta la prueba para empezar", null, null, 1, BossEvent.BossBarColor.WHITE, false);
		}
		if (Misiones.parado(j) || p.accion() && Lance.de(j) == null) {
			String quien = Misiones.conQuien(j);
			return new Meta(v + "parado", cabeza + "Habla con " + Misiones.corto(quien) + " para empezar", Lugares.quien(quien), Indicacion.vecino(quien), 0, BossEvent.BossBarColor.WHITE, false);
		}
		int lleva = Misiones.llevo(j), quedan = Misiones.segundos(j);
		String clave = v + Parcelas.cuenta(id).paso + "/" + lleva;
		String texto = p.que;
		Vec3 sitio = null;
		String icono = Indicacion.PUNTO;
		boolean marca = false;
		switch (p.tipo) {
			case "habla", "adivina", "caricia" -> {
				String quien = p.tipo.equals("habla") ? p.con : p.tipo.equals("adivina") ? v : "nube";
				sitio = Lugares.quien(quien);
				icono = Indicacion.vecino(quien);
			}
			case "visita" -> {
				sitio = Lugares.cerca(j, p.sitio);
				icono = Indicacion.sitio(p.sitio);
				marca = true;
			}
			case "carrera" -> {
				int punto = Misiones.punto(j);
				texto = p.tramos.get(punto) + " &7(" + (punto + 1) + " de " + p.sitios.size() + ")";
				sitio = Lugares.cerca(j, p.sitios.get(punto));
				icono = Indicacion.sitio(p.sitios.get(punto));
				marca = true;
			}
			case "noria" -> {
				if (Lugares.enNoria(j)) {
					texto = p.noche && !Lugares.deNoche(j) ? "Espera a que anochezca" : texto + " &e" + lleva + " de " + p.n + " s";
				} else {
					sitio = Lugares.cerca(j, "NORIA");
					icono = Indicacion.sitio("NORIA");
					marca = true;
				}
			}
			case "rastro" -> {
				sitio = Fiestas.rastro(j, p, lleva);
				texto = sitio != null ? "Vuelve al rastro de harina" : texto + " &e" + lleva + " de " + p.n + p.unidad;
			}
			case "trozos" -> {
				Fiestas.Trozo t = Fiestas.falta(j, p, Misiones.punto(j));
				if (t != null) {
					texto = "Recoge " + t.nombre() + " &7(" + (lleva + 1) + " de " + p.n + ")";
					sitio = t.sitio();
					icono = t.icono() == null ? Indicacion.PUNTO : t.icono();
				}
			}
			case "escena" -> {
				sitio = Entierro.donde();
				icono = "fiesta";
				marca = true;
				if (Entierro.cerca(j)) {
					texto = "Despide a la sardina";
					sitio = null;
				}
			}
			case "atrapa", "espanta", "golpea", "recoge", "torea", "vuela" -> {
				Lance l = Lance.de(j);
				texto += " &e" + lleva + " de " + p.n;
				sitio = l.rumbo();
				clave += "/" + l.vidas;
			}
			case "mira" -> texto = p.a.equals("luna") && !Lugares.deNoche(j) ? "Espera a que anochezca" : lleva > 0 ? texto + " &e" + lleva + " de " + p.n + " s" : texto;
			default -> texto += " &e" + lleva + " de " + p.n + p.unidad;
		}
		float lleno = p.n > 0 ? lleva / (float) p.n : 1;
		BossEvent.BossBarColor color = BossEvent.BossBarColor.YELLOW;
		if (quedan > 0) {
			lleno = p.segundos == 0 ? 1 : Math.min(1, quedan / (float) p.segundos);
			color = quedan <= 10 ? BossEvent.BossBarColor.RED : color;
			texto += (p.accion() ? " &7·" : "") + (quedan <= 10 ? " &c" : " &e") + quedan + " s";
		}
		Lance prueba = Lance.de(j);
		if (prueba != null) {
			cabeza = "&e" + corto + " &8· &f";
			texto += prueba.corazones();
		}
		return new Meta(clave, cabeza + texto, sitio, icono, lleno, color, marca);
	}

	/** Una flecha hacia ese sitio, según adónde mira, y los metros que faltan. */
	static MutableComponent rumbo(ServerPlayer j, Vec3 sitio) {
		double dx = sitio.x - j.getX(), dz = sitio.z - j.getZ();
		float hacia = (float) Math.toDegrees(Math.atan2(-dx, dz)) - j.getYRot();
		MutableComponent t = Component.literal("  ");
		if (PaqueteRecursos.tiene(j)) {
			t.append(Component.literal(Character.toString(0xE400 + Math.floorMod(Math.round(hacia / 22.5F), 16))).withStyle(s -> s.withFont(RUMBO).withColor(0x55FFFF)));
		} else {
			// En Bedrock, el dibujo de su paquete: con una flecha suelta, el juego cambia la letra de toda la frase.
			t.append(Component.translatableWithFallback("calvoscraft.rumbo." + Math.floorMod(Math.round(hacia / 22.5F), 16), "§b" + FLECHAS[Math.floorMod(Math.round(hacia / 45), 8)]));
		}
		return t.append(Texto.de(" &f" + Math.round(Math.hypot(dx, dz)) + " m"));
	}

	// --- Cada poco ----------------------------------------------------------------------------------------

	static void tick(MinecraftServer servidor) {
		int t = servidor.getTickCount();
		if (t % CADA != 0) {
			return;
		}
		for (ServerPlayer j : servidor.getPlayerList().getPlayers()) {
			if (!Sesion.iniciada(j) || j.level().dimension() == CalvosCraft.LIMBO || Bienvenida.ocupada(j)) {
				continue;
			}
			if (Juegos.juega(j)) {
				ocultar(j, linea(j));
				continue;
			}
			if (t % 20 == 0) {
				Recorrido.tick(j);
			}
			ver(j, t);
		}
	}

	private static void ocultar(ServerPlayer j, Linea l) {
		l.mapa = Indicacion.enviar(j, l.mapa, null, null, true);
		l.destino = null;
		if (l.barra != null) {
			l.barra.removeAllPlayers();
			l.barra = null;
		}
	}

	private static void ver(ServerPlayer j, int t) {
		Linea l = linea(j);
		int modo = Parcelas.cuenta(j.getUUID()).avanceVisto;
		Meta m = meta(j, l);
		if (m != null && !m.clave.equals(l.clave)) {
			l.clave = m.clave;
			l.hasta = t + RATO;
		}
		boolean ir = m != null && m.sitio != null && (Proteccion.ciudad(j) || fuera(l));
		// Lo que ha pedido él se ve siempre.
		boolean plan = m != null && m.clave.startsWith(Recorrido.CLAVE), buscando = plan || Lance.de(j) != null || l.busca != null && (!l.puesto && !deLugar(l) && !dePoste(l) || Proteccion.ciudad(j));
		if (m == null || modo == NUNCA && !buscando || modo == SOLO && !ir && !plan && t >= l.hasta && Misiones.segundos(j) == 0) {
			ocultar(j, l);
			return;
		}
		// El corazón, con el dibujo del juego: con el suelto, Bedrock cambia la letra de toda la frase.
		MutableComponent texto = Component.empty().append(Texto.de(Bedrock.es(j) ? m.texto.replace("♥", "&f\uE10C") : m.texto));
		if (m.clave.startsWith(Trompeta.TOCA)) {
			Marca.poner(texto, Trompeta.MARCA);
		}
		if (ir) {
			texto.append(rumbo(j, m.sitio));
		}
		Component dice = Bedrock.es(j) ? Bedrock.tactil(texto) : texto;
		// El globo, la caza y el tesoro se buscan por el rumbo: quien los sigue no recibe el punto exacto.
		boolean exacto = !fuera(l) || SITIO.equals(l.busca);
		l.mapa = Indicacion.enviar(j, l.mapa, m.icono, ir ? m.sitio : null, exacto);
		l.destino = ir ? new Destino(m.sitio, exacto, SITIO.equals(m.clave) ? l.amigo : null) : null;
		if (l.barra == null) {
			l.barra = new ServerBossEvent(UUID.randomUUID(), dice, m.color, BossEvent.BossBarOverlay.PROGRESS);
			l.barra.setProgress(m.lleno);
			l.barra.addPlayer(j);
		} else {
			// Solo viaja por la red lo que cambia.
			l.barra.setName(dice);
			l.barra.setColor(m.color);
			l.barra.setProgress(m.lleno);
			if (!l.barra.getPlayers().contains(j)) {
				l.barra.addPlayer(j);
			}
		}
		if (ir && m.marca && t % 20 == 0 && m.sitio.distanceToSqr(j.position()) < BRILLA * BRILLA) {
			j.level().sendParticles(j, ParticleTypes.WAX_ON, true, false, m.sitio.x, m.sitio.y + 1.6, m.sitio.z, 8, 0.25, 0.9, 0.25, 0);
		}
	}
}
