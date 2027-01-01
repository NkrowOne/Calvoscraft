package gg.calvos.craft.juego;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * La guardia de la fortaleza: de una a cuatro personas, cuando quieran, contra las oleadas del patio y sin el Rey Creeper.
 * Cada vez cambia una regla. El premio está en las cinco primeras; después siguen llegando, cada vez más fuertes, y lo que cuenta es la marca.
 */
final class Guardia extends Oleadas {
	private static final int DURA = 10 * 60 * 20;
	/** Cada cuánto se trae al centro a las últimas criaturas de una oleada. */
	private static final int ACERCA = 15 * 20;
	/** Lo que se cobra por cada oleada superada, hasta la quinta, y por cuánto se multiplica en grupo. */
	private static final int POR_OLEADA = 15, EN_GRUPO = 2;
	/** Con qué nombre se guardan las marcas: en grupo es más fácil llegar lejos, porque quien cae vuelve. */
	static final String A_SOLAS = "guardia", JUNTOS = "guardia_grupo";
	private static final String CAPITAN = "Capitán enemigo";

	/** Lo que traen las que llegan después de la quinta, por turnos, y lo que se lee al empezarlas. */
	private static final List<List<Clase>> EXTRAS = List.of(
		List.of(Clase.VERDUGO, Clase.VERDUGO, Clase.ESQUELETO, Clase.ESQUELETO, Clase.GUARDIA),
		List.of(Clase.ARANA, Clase.ARANA, Clase.CREEPER, Clase.CREEPER, Clase.MOMIA),
		List.of(Clase.MOMIA, Clase.ESQUELETO, Clase.ARANA, Clase.CREEPER, Clase.GUARDIA, Clase.VERDUGO)
	);
	private static final String[] AVISAN_EXTRAS = {"&fVerdugos y arqueros", "&fArañas y creepers", "&fVienen de todas clases"};

	/** Lo que cambia de una guardia a otra. */
	private enum Regla {
		NIEBLA("A oscuras", "Apenas se ve: escucha por dónde vienen", MobEffects.DARKNESS),
		ARQUEROS("Solo arqueros", "Cúbrete con el escudo y acércate", null),
		SIN_ESCUDO("Sin escudo", "A cambio, corres más", MobEffects.SPEED),
		HORDA("Horda", "Vienen el doble, con media vida", null);

		private final String nombre, que;
		/** El efecto que tienen todos mientras juegan, o null. */
		private final Holder<MobEffect> efecto;

		Regla(String nombre, String que, Holder<MobEffect> efecto) {
			this.nombre = nombre;
			this.que = que;
			this.efecto = efecto;
		}
	}

	/** Para probar una regla sin esperar a que salga: -Dcalvoscraft.guardia=niebla. */
	private static final String PRUEBA = System.getProperty("calvoscraft.guardia", "").toUpperCase(Locale.ROOT);
	/** La última que salió: no se repite dos veces seguidas. */
	private static Regla ultima;

	private final Regla regla;

	Guardia(ServerLevel nivel) {
		super(Tipo.GUARDIA, nivel);
		List<Regla> l = new ArrayList<>(Arrays.asList(Regla.values()));
		l.remove(ultima);
		this.regla = Arrays.stream(Regla.values()).filter(r -> r.name().equals(PRUEBA)).findFirst().orElse(l.get(this.azar.nextInt(l.size())));
	}

	/** Lo más que se gana, sin contar lo que ya se haya cobrado hoy. */
	static int premio(boolean grupo) {
		return OLEADAS * POR_OLEADA * (grupo ? EN_GRUPO : 1);
	}

	// --- Lo que se lleva ----------------------------------------------------------------------------------

	@Override
	ItemStack arma() {
		return util(Items.IRON_SWORD, "&fEspada", "&7De la armería de la fortaleza");
	}

	@Override
	void equipar(Jugador p) {
		super.equipar(p);
		if (this.regla == Regla.SIN_ESCUDO) {
			p.j.setItemSlot(EquipmentSlot.OFFHAND, ItemStack.EMPTY);
		}
		if (this.t > 0) {
			this.aplicar(p); // Vuelve después de caer.
		}
	}

	/** Sin partículas y para toda la partida. Se quita solo: al salir se recuperan los efectos de antes. */
	private void aplicar(Jugador p) {
		if (this.regla.efecto != null) {
			p.j.addEffect(new MobEffectInstance(this.regla.efecto, DURA, 0, false, false));
		}
	}

	@Override
	void preparar() {
		ultima = this.regla;
		this.limpiar();
		this.ponerRejas();
	}

	// --- Las oleadas --------------------------------------------------------------------------------------

	@Override
	void tick() {
		if (this.t == 1) {
			this.son = Math.max(1, (int) this.jugaban());
		}
		if (this.t == 20) {
			this.vivos().forEach(this::aplicar);
			for (Jugador p : this.dentro()) {
				Juegos.titulo(p.j, "&e&l" + this.regla.nombre, "&f" + this.regla.que, 5, 60, 10);
				p.j.sendSystemMessage(Texto.aviso("&fLa regla de esta guardia: &e" + this.regla.nombre + "&f. " + this.regla.que + "."));
			}
		}
		this.oleadas();
		this.mandar();
		this.cuidar();
		this.rejas.forEach(Reja::tick);
		if (this.t % ACERCA == 0) {
			this.acercar();
		}
	}

	/** Aquí la oleada no acaba por tiempo: si una de las últimas se queda encaramada o lejos de todos, vuelve al centro del patio. */
	private void acercar() {
		for (Mob m : this.tropa) {
			if (m.hasGlowingTag() && this.vivos().stream().noneMatch(p -> p.j.distanceTo(m) < 8)) {
				m.teleportTo(this.cx + 0.5, this.suelo + 1, -8);
			}
		}
	}

	@Override
	boolean sigue() {
		return true;
	}

	/** Aquí no llega la siguiente hasta que se acaba con todos: cada oleada de la marca está superada de verdad. */
	@Override
	int aguanta() {
		return DURA;
	}

	/** Se cuenta otra vez a los que siguen: si alguien se ha ido, los demás no se quedan con sus enemigos. */
	@Override
	void empezarOleada() {
		this.son = Math.max(1, (int) this.todos.stream().filter(p -> p.juega && Juegos.sigue(p)).count());
		super.empezarOleada();
	}

	@Override
	int cuantas(int w) {
		int n = super.cuantas(w) - (this.son == 1 ? Math.max(0, w - 3) : 0); // A solas nadie más distrae a los de la cuarta en adelante.
		return this.regla == Regla.HORDA ? n * 2 : this.regla == Regla.ARQUEROS ? Math.max(2, Math.round(n * 0.7F)) : n;
	}

	@Override
	List<Clase> mezcla(int w) {
		return this.regla == Regla.ARQUEROS ? List.of(Clase.ESQUELETO) : w > OLEADAS ? EXTRAS.get((w - OLEADAS - 1) % EXTRAS.size()) : super.mezcla(w);
	}

	@Override
	int capitanes(int w) {
		return this.regla == Regla.ARQUEROS ? 0 : w > OLEADAS ? (w - OLEADAS + 1) / 2 : super.capitanes(w);
	}

	@Override
	String avisa(int w) {
		if (this.regla == Regla.ARQUEROS) {
			return w == 1 ? "&fNo te quedes al descubierto" : "&fLlegan más arqueros";
		}
		if (w == 2 && this.regla == Regla.SIN_ESCUDO) {
			return "&fHay arqueros: no te quedes quieto";
		}
		return w > OLEADAS ? AVISAN_EXTRAS[(w - OLEADAS - 1) % AVISAN_EXTRAS.length] : w == OLEADAS ? "&fEl capitán y su tropa" : super.avisa(w);
	}

	@Override
	String superada() {
		Marcador.Marca m = Marcador.marca(this.jugaban() == 1 ? A_SOLAS : JUNTOS);
		return m != null && this.superadas == m.valor + 1 && (this.jugaban() == 1 || this.son > 1) ? "&6&l¡Récord del servidor! &fRecuperas salud" : "&a&l¡Oleada superada! &fRecuperas salud";
	}

	@Override
	void acabarOleada() {
		super.acabarOleada();
		if (this.superadas == OLEADAS) {
			this.dentro().stream().filter(p -> p.juega).forEach(p -> Juegos.titulo(p.j, "&a&l¡Conseguido!", "&fSiguen llegando: ve a por el récord", 5, 65, 10));
			this.suena(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1);
		}
	}

	@Override
	Mob nacer(Clase que, int puerta) {
		Mob m = super.nacer(que, puerta);
		if (que == Clase.CAPITAN) {
			m.setCustomName(Component.literal(CAPITAN));
		} else if (this.regla == Regla.HORDA) {
			poner(m, Attributes.MAX_HEALTH, Math.max(1, m.getMaxHealth() / 2));
			m.setHealth(m.getMaxHealth());
		}
		return m;
	}

	@Override
	float dano(LivingEntity victima, DamageSource fuente, float cuanto) {
		float n = super.dano(victima, fuente, cuanto);
		return this.regla == Regla.HORDA && victima instanceof ServerPlayer ? n * 0.5F : n;
	}

	/** Quien ha caído ayuda desde arriba: un tomate aparta a quien le da. */
	@Override
	void tomate(ServerPlayer j, Entity e) {
		if (e instanceof Mob m && m.entityTags().contains(TROPA)) {
			double x = m.getX() - j.getX(), z = m.getZ() - j.getZ(), largo = Math.max(1, Math.hypot(x, z));
			m.push(x / largo * 0.6, 0.3, z / largo * 0.6);
		}
	}

	// --- Reglas -------------------------------------------------------------------------------------------

	@Override
	boolean esJefe(Entity e) {
		return false;
	}

	@Override
	void flecha(ServerPlayer j, AABB caja, double cuanto) {
	}

	@Override
	boolean tocar(Jugador a, Entity e) {
		return e.entityTags().contains(TROPA);
	}

	/** Con las cinco ya está ganada, aunque caigan después. */
	@Override
	boolean gana() {
		return this.superadas >= OLEADAS;
	}

	@Override
	boolean acabada() {
		return this.t > 1 && (this.vivos().isEmpty() || this.t >= DURA);
	}

	@Override
	String barra() {
		return (this.oleada == 0 ? "&fLa guardia de la fortaleza" : "&f" + this.regla.nombre + " &7· " + super.barra()) + (this.t > DURA - 60 * 20 ? " &7· &c" + Math.max(0, (DURA - this.t) / 20) + " s" : "");
	}

	@Override
	void rematar() {
		this.cola.clear();
		if (this.vivos().isEmpty()) {
			this.tropa.forEach(m -> m.setTarget(null));
			return;
		}
		for (Mob m : this.tropa) {
			this.polvo(ParticleTypes.POOF, m.position().add(0, 1, 0), 14, 0.3, 0.6, 0.05);
			m.discard();
		}
		this.tropa.clear();
	}

	// --- El premio y las marcas ---------------------------------------------------------------------------

	@Override
	int porParte() {
		return POR_OLEADA;
	}

	@Override
	String balance(boolean gana, int n) {
		return this.superadas == 0 ? "&fLa primera oleada ha podido " + (n == 1 ? "contigo. " : "con vosotros. ") : "&f" + this.lasSuperadas(n);
	}

	/** Los que cobran: han empezado, siguen aquí y han jugado de verdad. */
	private List<Jugador> cumplen() {
		return this.todos.stream().filter(p -> p.juega && Juegos.sigue(p) && p.participa()).toList();
	}

	/** A quién le cuenta para las misiones: con una oleada superada basta. */
	List<Jugador> cuentan() {
		return this.superadas > 0 ? this.cumplen() : List.of();
	}

	/** Si han acabado dos o más: empezar con alguien que se va enseguida no es jugar en grupo. */
	boolean enGrupo() {
		return this.cumplen().size() > 1;
	}

	/** Cada uno cobra por las oleadas superadas, también quien ha caído. @param dura lo que se queda en pantalla */
	void premiar(List<Jugador> dentro, int dura) {
		List<Jugador> cumplen = this.cumplen();
		int n = (int) this.jugaban(), hechas = this.superadas, paga = Math.min(hechas, OLEADAS) * this.porParte() * (this.enGrupo() ? EN_GRUPO : 1);
		Map<UUID, Integer> monedas = new HashMap<>();
		if (paga > 0) {
			cumplen.forEach(p -> monedas.put(id(p), paga));
		}
		Map<UUID, Integer> cobran = Marcador.repartir(Map.of(), monedas, List.of()); // Sin puntos de la semana: se puede jugar cuando se quiera.
		// Quien ha empezado en grupo y acaba sin compañía no deja marca: no sería ni de grupo ni a solas.
		String juego = this.enGrupo() ? JUNTOS : n == 1 && !cumplen.isEmpty() ? A_SOLAS : null;
		Marcador.Marca antes = juego == null ? null : Marcador.marca(juego);
		Map<UUID, Integer> suyas = new HashMap<>();
		if (juego != null) {
			cumplen.forEach(p -> suyas.put(id(p), Marcador.propia(juego, id(p))));
		}
		boolean record = juego != null && hechas > 0 && Marcador.marcar(juego, cumplen.stream().map(Partida::id).toList(), hechas);
		for (Jugador p : dentro) {
			int cobra = cobran.getOrDefault(id(p), 0), suya = suyas.getOrDefault(id(p), 0);
			boolean cumple = cumplen.contains(p), mejor = cumple && suya > 0 && hechas > suya;
			String fin = this.gana() ? "&6&l¡Victoria!" : !p.juega ? "&f&lHa terminado" : !this.vivos().isEmpty() ? "&f&l¡Tiempo!" : n == 1 ? "&c&lHas caído" : "&c&lHabéis caído";
			String que = hechas == 0 ? "" : "&f" + this.tipo.medida(hechas) + (cobra > 0 ? " &7· &e+¤" + cobra : "");
			Juegos.titulo(p.j, cumple && record ? "&6&l¡Récord!" : mejor ? "&a&l¡Tu mejor marca!" : fin, que, 0, dura, 10);
			Juegos.sonar(p.j, this.gana() || record || mejor ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_BURP, 0.8F, this.gana() || record || mejor ? 1 : 0.6F);
			if (!p.juega) {
				continue;
			}
			p.j.sendSystemMessage(Texto.aviso(this.balance(this.gana(), n) + (cobra > 0 ? "&e+¤" + cobra + "&f. " : "")
				+ (record && cumple ? "Es el nuevo récord del servidor." : antes == null ? "" : "El récord" + (n == 1 ? " a solas" : " en grupo") + " es " + (n == 1 && antes.quien.equals(id(p)) ? "tuyo" : "de &e" + Marcador.quienes(antes)) + "&f: " + this.tipo.medida(antes.valor) + ".")));
			String mas = this.mejor();
			if (!mas.isEmpty()) {
				p.j.sendSystemMessage(Texto.aviso(mas + "&f."));
			}
		}
	}
}
