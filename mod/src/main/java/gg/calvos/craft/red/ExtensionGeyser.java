package gg.calvos.craft.red;

import gg.calvos.craft.Bedrock;
import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Criatura;
import gg.calvos.craft.ciudad.Esbirro;
import gg.calvos.craft.ciudad.Esqueleto;
import gg.calvos.craft.ciudad.Fiera;
import gg.calvos.craft.ciudad.FigurasBedrock;
import gg.calvos.craft.ciudad.MapaBedrock;
import gg.calvos.craft.ciudad.NoriaBedrock;
import gg.calvos.craft.ciudad.Senales;
import gg.calvos.craft.ciudad.TumbaBedrock;
import gg.calvos.craft.juego.Formularios;
import gg.calvos.craft.juego.Localizador;
import gg.calvos.craft.juego.Musica;
import gg.calvos.craft.juego.PielesBedrock;
import gg.calvos.craft.juego.Ropa;
import gg.calvos.craft.juego.Tapete;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import org.cloudburstmc.math.vector.Vector2f;
import org.geysermc.event.PostOrder;
import org.geysermc.event.subscribe.Subscribe;
import org.geysermc.geyser.api.connection.GeyserConnection;
import org.geysermc.geyser.api.entity.custom.CustomEntityDefinition;
import org.geysermc.geyser.api.entity.data.GeyserEntityDataTypes;
import org.geysermc.geyser.api.entity.property.GeyserEntityProperty;
import org.geysermc.geyser.api.entity.property.type.GeyserFloatEntityProperty;
import org.geysermc.geyser.api.entity.property.type.GeyserIntEntityProperty;
import org.geysermc.geyser.api.entity.type.GeyserEntity;
import org.geysermc.geyser.api.event.bedrock.SessionLoadResourcePacksEvent;
import org.geysermc.geyser.api.event.bedrock.SessionLoginEvent;
import org.geysermc.geyser.api.event.connection.SessionDefineCustomWaypointsEvent;
import org.geysermc.geyser.api.event.java.ServerSpawnEntityEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineCustomBlocksEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntitiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserDefineEntityPropertiesEvent;
import org.geysermc.geyser.api.event.lifecycle.GeyserPostInitializeEvent;
import org.geysermc.geyser.api.extension.Extension;
import org.geysermc.geyser.api.util.Identifier;
import org.geysermc.geyser.api.waypoint.CustomWaypointStyle;
import org.geysermc.geyser.session.GeyserSession;
import org.geysermc.floodgate.util.DeviceOs;

/**
 * Enseña a Geyser las entidades propias que dibuja el paquete de servidor/bedrock. La carga Geyser, no Fabric: ver {@link PrepararGeyser}.
 */
public final class ExtensionGeyser implements Extension {
	private static final CustomEntityDefinition NORIA = definicion("noria");
	private static final CustomEntityDefinition SENAL = definicion("senal");
	/** Las de {@link FigurasBedrock}, con lo que puede cambiar en cada una. */
	private static final Map<String, CustomEntityDefinition> FIGURAS = Stream.concat(Stream.of("persona", "zona_ivy", "rotulo", "pieza", "avioneta", "obra", "obra_grande", "obra_juego", "obra_rotulo", "obra_juguete", "expuesto", "cielo", "mueble", "ruleta", "tragaperras", "rueda", "bote", "lluvia", "esbirro_alcaide", "esbirro_saetera", "esbirro_verdugo", "mano", "plato", "fichas", "pizarra", "marcador", "megaloot", "veta", "caida", "cifras", "cordel", "avance", "cohete", "torre", "garra", "cubos", "haces", "cartel"), Criatura.TODAS.keySet().stream())
		.collect(Collectors.toMap(n -> n, ExtensionGeyser::definicion));

	private static final Object PREPARA = new Object();

	private MusicaGeyser musica;
	private GeyserIntEntityProperty fase;
	private GeyserIntEntityProperty cual;
	/** Por el nombre de la figura y el de la propiedad. */
	private final Map<String, GeyserEntityProperty<?>> propiedades = new HashMap<>();

	private static CustomEntityDefinition definicion(String nombre) {
		return CustomEntityDefinition.of(Identifier.of("calvoscraft:" + nombre));
	}

	@Subscribe
	public void entidades(GeyserDefineEntitiesEvent e) {
		e.register(NORIA);
		e.register(SENAL);
		FIGURAS.values().forEach(e::register);
	}

	@Subscribe
	public void bloques(GeyserDefineCustomBlocksEvent e) {
		BloquesGeyser.registrar(e);
	}

	@Subscribe
	public void propiedades(GeyserDefineEntityPropertiesEvent e) {
		this.fase = e.registerIntegerProperty(NORIA.identifier(), Identifier.of("calvoscraft:fase"), 0, 255, 0);
		this.cual = e.registerIntegerProperty(SENAL.identifier(), Identifier.of("calvoscraft:senal"), 0, Senales.cuantos(), 0);
		this.entera(e, "persona", "cual", 63);
		this.entera(e, "persona", "cara", 15);
		this.entera(e, "persona", "gesto", 127); // Los de Ivy y, desde 16, dos por cada gesto de los vecinos (ver Reaccion).
		this.entera(e, "persona", "senal", 3);
		this.entera(e, "rotulo", "cual", 1023);
		this.entera(e, "pieza", "cual", 63);
		this.entera(e, "avioneta", "fase", 255);
		Criatura.TODAS.forEach((cual, valores) -> {
			this.entera(e, cual, "gesto", 63);
			this.entera(e, cual, "golpe", 3);
			this.decimal(e, cual, "ritmo", 4);
			valores.forEach(v -> this.decimal(e, cual, v, 1));
		});
		for (String talla : FigurasBedrock.TALLAS) {
			this.entera(e, "obra" + talla, "cual", 1023); // Como en los muebles, por encima del tope saldrían con la misma figura.
			this.entera(e, "obra" + talla, "abierto", 1);
			this.giro(e, "obra" + talla);
		}
		this.decimal(e, "obra_juguete", "cabeceo", 90);
		this.entera(e, "expuesto", "cual", 1023);
		this.giro(e, "expuesto");
		this.decimal(e, "expuesto", "vuelta", 360);
		this.decimal(e, "expuesto", "escala", 4);
		this.giro(e, "cordel");
		this.decimal(e, "cordel", "cabeceo", 90);
		this.decimal(e, "cordel", "largo", 32);
		this.entera(e, "cubos", "fase", 3); // Las de EnCubos.
		for (int i = 0; i < 2 * Ropa.ZONAS; i++) {
			this.entera(e, "cubos", "c" + i, 127); // Los de la paleta de Ropa.
		}
		for (Esbirro.Quien q : Esbirro.Quien.values()) {
			this.entera(e, q.tipo(), "gesto", 63);
			this.entera(e, q.tipo(), "golpe", 3);
			this.decimal(e, q.tipo(), "ritmo", 4);
		}
		this.entera(e, "cielo", "cual", 7);
		this.entera(e, "mueble", "cual", 4095); // Por encima del tope, Geyser deja el tope: todos saldrían con la misma figura.
		this.giro(e, "mueble");
		this.entera(e, "cartel", "cual", 15);
		this.giro(e, "cartel");
		this.giro(e, "rotulo");
		this.giro(e, "zona_ivy");
		this.entera(e, "ruleta", "premio", 63);
		this.entera(e, "ruleta", "semilla", 255);
		this.entera(e, "ruleta", "fase", 3);
		this.decimal(e, "ruleta", "sale", 64);
		this.decimal(e, "ruleta", "para", 64);
		this.giro(e, "ruleta");
		// El Casino (ver SalaSuerte).
		for (String carrete : new String[] {"a", "b", "c"}) {
			this.entera(e, "tragaperras", carrete, 11);
		}
		this.entera(e, "tragaperras", "tirada", 255);
		this.entera(e, "tragaperras", "tema", 6);
		this.entera(e, "tragaperras", "gesto", 127);
		this.giro(e, "tragaperras");
		this.entera(e, "rueda", "tirada", 255);
		this.decimal(e, "rueda", "para", 360);
		this.giro(e, "rueda");
		this.entera(e, "bote", "monedas", 99999);
		this.giro(e, "bote");
		this.entera(e, "lluvia", "cuantas", 31);
		this.entera(e, "lluvia", "entra", 1);
		this.entera(e, "lluvia", "sale", 63);
		this.giro(e, "lluvia");
		// Las mesas del Casino (ver MesasCasino).
		for (int i = 0; i < 8; i++) {
			this.entera(e, "mano", "c" + i, 53);
		}
		this.entera(e, "mano", "suma", 22);
		this.entera(e, "mano", "crupier", 1);
		this.giro(e, "mano");
		this.entera(e, "plato", "para", 36);
		this.entera(e, "plato", "tirada", 255);
		this.giro(e, "plato");
		// Las fichas de quince casillas del tapete en cada una.
		for (char quince = 'a'; quince <= 'a' + (Tapete.CASILLAS - 1) / 15; quince++) {
			this.entera(e, "fichas", String.valueOf(quince), 32767);
		}
		this.giro(e, "fichas");
		for (int i = 1; i <= 6; i++) {
			this.entera(e, "cerdo" + i, "flecha", 1);
			this.entera(e, "cerdo" + i, "puesto", 6);
		}
		for (int i = 0; i < 6; i++) {
			this.entera(e, "pizarra", "p" + i, 14);
		}
		this.entera(e, "pizarra", "fase", 2);
		this.giro(e, "pizarra");
		for (int i = 0; i < 6; i++) {
			this.entera(e, "marcador", "p" + i, 14);
			this.entera(e, "marcador", "v" + i, 5);
			this.entera(e, "marcador", "x" + i, 127);
		}
		this.entera(e, "marcador", "fase", 2);
		this.entera(e, "marcador", "corre", 1);
		this.giro(e, "marcador");
		// Las máquinas del Casino (ver MaquinaMegaloot, MaquinaVeta, MaquinaCaida y Cifras).
		for (String rodillo : new String[] {"a", "b", "c", "d", "e"}) {
			this.entera(e, "megaloot", rodillo, 7);
		}
		this.entera(e, "megaloot", "nivel", 4);
		this.entera(e, "megaloot", "monedas", 1);
		this.entera(e, "megaloot", "tirada", 255);
		this.giro(e, "megaloot");
		for (int fila = 0; fila < 5; fila++) {
			this.entera(e, "veta", "hay" + fila, 7775);
			this.entera(e, "veta", "cae" + fila, 7775);
			this.entera(e, "veta", "rompe" + fila, 31);
		}
		this.entera(e, "veta", "nuevos", 7775);
		this.entera(e, "veta", "fase", 2);
		this.entera(e, "veta", "paso", 255);
		this.giro(e, "veta");
		this.entera(e, "caida", "camino", 4095);
		this.giro(e, "caida");
		this.entera(e, "cifras", "monedas", 99999);
		this.entera(e, "cifras", "resta", 1);
		this.decimal(e, "cifras", "talla", 4);
		this.giro(e, "cifras");
		this.entera(e, "cohete", "fase", 2);
		this.giro(e, "cohete");
		for (int planta = 0; planta < 8; planta++) {
			this.entera(e, "torre", "f" + planta, 26);
		}
		this.entera(e, "torre", "planta", 8);
		this.giro(e, "torre");
		this.entera(e, "garra", "fase", 2);
		this.entera(e, "garra", "columna", 4);
		this.entera(e, "garra", "agarra", 1);
		this.decimal(e, "garra", "desde", 40);
		this.giro(e, "garra");
		this.entera(e, "avance", "obra", 3);
		this.entera(e, "avance", "fase", 5);
		this.entera(e, "avance", "lleva", 999999);
		this.entera(e, "avance", "meta", 999999);
		this.entera(e, "avance", "mes", 12);
		NoriaBedrock.avisador = this::avisar;
		FigurasBedrock.avisador = this::avisar;
		MapaBedrock.avisador = new MapaBedrock.Avisador() {
			@Override
			public void mapa(UUID jugador, boolean ve) {
				ExtensionGeyser.this.mapa(jugador, ve);
			}

			@Override
			public void juego(UUID jugador, boolean dentro) {
				ExtensionGeyser.this.juego(jugador, dentro);
			}
		};
		TumbaBedrock.cabezas = new CabezasGeyser(this.geyserApi());
		if (FabricLoader.getInstance().isModLoaded("audioplayer")) {
			Musica.reparto = this.musica = new MusicaGeyser(this.geyserApi());
		}
		Formularios.emisor = new FormulariosGeyser(this.geyserApi());
	}

	private static Bedrock.Aparato aparato(DeviceOs cual) {
		return switch (cual) {
			case GOOGLE, IOS, AMAZON, WINDOWS_PHONE -> Bedrock.Aparato.MOVIL;
			case PS4, NX, XBOX, TVOS -> Bedrock.Aparato.CONSOLA;
			case UWP, WIN32, OSX, LINUX -> Bedrock.Aparato.ORDENADOR;
			case null, default -> Bedrock.Aparato.OTRO;
		};
	}

	/** Lo que sale en la barra de localización (juego/Localizador.java). */
	@Subscribe
	public void marcas(SessionDefineCustomWaypointsEvent e) {
		// El punto de Minecraft, más pequeño cuanto más lejos esté el amigo.
		e.register(Identifier.of(CalvosCraft.ID, Localizador.AMIGO), marca("ui/locator_bar_dot_0", d -> d < 300 ? 1F : d < 600 ? 0.8F : 0.6F));
		for (String dibujo : List.of(Localizador.TUMBA, Localizador.DESTINO)) {
			e.register(Identifier.of(CalvosCraft.ID, dibujo), marca("ui/calvoscraft/localizador/" + dibujo, d -> 1F));
		}
	}

	private static CustomWaypointStyle marca(String dibujo, UnaryOperator<Float> mide) {
		return new CustomWaypointStyle() {
			@Override
			public String texturePath(Identifier estilo, float distancia) {
				return dibujo;
			}

			@Override
			public Vector2f textureSize(Identifier estilo, float distancia) {
				return Vector2f.from(mide.apply(distancia));
			}
		};
	}

	@Subscribe
	public void lista(GeyserPostInitializeEvent e) {
		AvisosGeyser.preparar(this.geyserApi());
		TeclasGeyser.preparar(this.geyserApi());
		PosturaGeyser.preparar(this.geyserApi());
		Bedrock.aparatos = quien -> this.geyserApi().connectionByUuid(quien) instanceof GeyserSession s && s.getClientData() != null ? aparato(s.getClientData().getDeviceOs()) : Bedrock.Aparato.OTRO;
		PielesBedrock.original = quien -> this.geyserApi().connectionByUuid(quien) instanceof GeyserSession s ? PielGeyser.de(s) : null;
		HoraGeyser.preparar();
	}

	/**
	 * El paquete de los gestos lo prepara Emotecraft cuando alguien lo pide por primera vez, y no admite que se lo pidan dos a la vez: tras un reinicio,
	 * quien entraba junto a otro se quedaba fuera. Aquí se preparan de uno en uno, antes de enviárselos.
	 */
	@Subscribe(postOrder = PostOrder.LAST)
	public void preparar(SessionLoadResourcePacksEvent e) {
		synchronized (PREPARA) {
			e.resourcePacks().forEach(p -> p.codec().size());
		}
	}

	@Subscribe
	public void canciones(SessionLoadResourcePacksEvent e) {
		if (this.musica != null) {
			this.musica.entra(e);
		}
	}

	@Subscribe
	public void skin(SessionLoginEvent e) {
		if (e.connection() instanceof GeyserSession s) {
			PielGeyser.llega(s);
		}
	}

	private void entera(GeyserDefineEntityPropertiesEvent e, String figura, String nombre, int hasta) {
		this.propiedades.put(figura + "." + nombre, e.registerIntegerProperty(FIGURAS.get(figura).identifier(), Identifier.of("calvoscraft:" + nombre), 0, hasta, 0));
	}

	private void giro(GeyserDefineEntityPropertiesEvent e, String figura) {
		this.decimal(e, figura, "giro", 360);
	}

	private void decimal(GeyserDefineEntityPropertiesEvent e, String figura, String nombre, float hasta) {
		this.propiedades.put(figura + "." + nombre, e.registerFloatProperty(FIGURAS.get(figura).identifier(), Identifier.of("calvoscraft:" + nombre), -hasta, hasta, 0F));
	}

	@Subscribe
	public void aparece(ServerSpawnEntityEvent e) {
		FigurasBedrock.Figura f = FigurasBedrock.de(e.uuid());
		if (f != null) {
			e.definition(FIGURAS.get(f.tipo()));
			Map<String, Float> valores = f.para(e.connection().javaUuid());
			e.preSpawnConsumer(figura -> {
				switch (f.tipo()) {
					case "persona" -> {
					}
					case "rey_creeper", "casero", "presidenta", "portero", "capitan" -> cuerpo(figura, Esqueleto.de(f.tipo()).ancho, Esqueleto.de(f.tipo()).alto);
					case "tejedora", "jabali", "penasco" -> {
						Fiera.Especie q = Fiera.Especie.de(f.tipo());
						cuerpo(figura, q.ancho(), q.alto());
					}
					case "esbirro_alcaide", "esbirro_saetera", "esbirro_verdugo" -> {
						Esbirro.Quien q = Esbirro.Quien.de(f.tipo());
						cuerpo(figura, q.ancho(), q.alto());
					}
					default -> cuerpo(figura, 0, 0); // No se toca ni estorba al apuntar a lo que hay detrás.
				}
				valores.forEach((nombre, valor) -> this.cambiar(figura, f.tipo(), nombre, valor));
			});
			return;
		}
		if (NoriaBedrock.ID.equals(e.uuid())) {
			e.definition(NORIA);
			e.preSpawnConsumer(noria -> {
				cuerpo(noria, 0, 0);
				noria.updateProperty(this.fase, NoriaBedrock.fase());
			});
			return;
		}
		int puesto = Senales.puesto(e.uuid());
		if (puesto > 0) {
			e.definition(SENAL);
			e.preSpawnConsumer(senal -> {
				cuerpo(senal, 0, 0);
				senal.updateProperty(this.cual, puesto);
			});
		}
	}

	private static void cuerpo(GeyserEntity e, float ancho, float alto) {
		e.override(GeyserEntityDataTypes.WIDTH, ancho);
		e.override(GeyserEntityDataTypes.HEIGHT, alto);
	}

	private void cambiar(GeyserEntity e, String figura, String nombre, float valor) {
		switch (this.propiedades.get(figura + "." + nombre)) {
			case GeyserIntEntityProperty p -> e.updateProperty(p, Math.round(valor));
			case GeyserFloatEntityProperty p -> e.updateProperty(p, valor);
			default -> throw new IllegalStateException(figura + "." + nombre);
		}
	}

	private GeyserEntity buscar(UUID jugador, UUID entidad) {
		GeyserConnection c = this.geyserApi().connectionByUuid(jugador);
		return c == null ? null : c.entities().byUuid(entidad);
	}

	/** La regla de «días jugados» no se usa para nada más: el paquete de Bedrock enseña el plano mientras está encendida. */
	private void mapa(UUID jugador, boolean ve) {
		if (this.geyserApi().connectionByUuid(jugador) instanceof GeyserSession s) {
			s.sendGameRule("showdaysplayed", ve);
			// Sin el aviso de «Nueva receta», como en Java: saldría en el sitio de nuestras tarjetas.
			s.sendGameRule("showrecipemessages", false);
		}
	}

	/** Sin coordenadas, el paquete de Bedrock sabe que hay partida: el chat termina encima del rótulo. Al salir, vuelven si el jugador las quiere. */
	private void juego(UUID jugador, boolean dentro) {
		if (this.geyserApi().connectionByUuid(jugador) instanceof GeyserSession s) {
			if (dentro) {
				s.sendGameRule("showcoordinates", false);
			} else {
				s.getPreferencesCache().updateShowCoordinates();
			}
		}
	}

	private void avisar(UUID jugador, int nueva) {
		GeyserEntity noria = this.buscar(jugador, NoriaBedrock.ID);
		if (noria != null) {
			noria.updateProperty(this.fase, nueva);
		}
	}

	private void avisar(UUID jugador, UUID figura, String propiedad, float valor) {
		FigurasBedrock.Figura f = FigurasBedrock.de(figura);
		GeyserEntity e = this.buscar(jugador, figura);
		if (f != null && e != null) {
			this.cambiar(e, f.tipo(), propiedad, valor);
		}
	}
}
