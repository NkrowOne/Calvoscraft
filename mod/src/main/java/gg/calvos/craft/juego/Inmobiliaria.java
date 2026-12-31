package gg.calvos.craft.juego;

import gg.calvos.craft.CalvosCraft;
import gg.calvos.craft.ciudad.Obras;
import gg.calvos.craft.ciudad.Plano;
import gg.calvos.craft.ciudad.Senales;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/** La compraventa de parcelas entre jugadores: solo las medianas y las grandes, y siempre se entregan vacías. */
public final class Inmobiliaria {
	/** Lo que se queda la ciudad, en tanto por ciento. */
	static final int COMISION = 10;
	/** El último día en que cada uno ha salido en el chat por poner algo en venta. */
	private static final Map<UUID, Long> ANUNCIADOS = new HashMap<>();

	private Inmobiliaria() {
	}

	/** La mitad de lo que cobra la ciudad, o más si a quien vende no le queda margen para dejarla tan barata (ver Traspasos). Quien es nuevo, lo mismo que la ciudad. */
	static int minimo(ServerPlayer j, Plano.Tamano t) {
		return Antiguedad.cumple(j.getUUID()) ? Math.max(t.precio / 2, t.precio - Traspasos.margen(j.getUUID())) : t.precio;
	}

	static int maximo(ServerPlayer j, Plano.Tamano t) {
		return Antiguedad.cumple(j.getUUID()) ? t.precio * 3 : t.precio;
	}

	static int cobra(int precio) {
		return precio - precio * COMISION / 100;
	}

	/** Los barrios, con los nombres de los carteles y el color más parecido al suyo. */
	enum Zona {
		NORTE("&d", Items.CONCRETE.pick(DyeColor.PURPLE)), SUR("&6", Items.CONCRETE.pick(DyeColor.ORANGE)), ESTE("&a", Items.CONCRETE.pick(DyeColor.LIME)), OESTE("&b", Items.CONCRETE.pick(DyeColor.LIGHT_BLUE)),
		ARTES("&c", Items.CONCRETE.pick(DyeColor.RED));

		/** Su clave en los dibujos y en senales.json. */
		final String clave = this.name().toLowerCase(Locale.ROOT);
		final String nombre = "Barrio " + (this.name().equals("ARTES") ? "de las " : "") + this.name().charAt(0) + this.clave.substring(1);
		final String color;
		final Item icono;

		Zona(String color, Item icono) {
			this.color = color;
			this.icono = icono;
		}

		/** Lo que dice el cartel de esa parcela. */
		static Zona de(Plano.Parcela p) {
			return valueOf(Senales.barrio(p.id()).toUpperCase(Locale.ROOT));
		}
	}

	/** De la más barata a la más cara. @param t el tamaño, o null para todas */
	static List<Plano.Parcela> enVenta(Plano.Tamano t) {
		return Plano.PARCELAS.stream().filter(p -> (t == null || p.tamano() == t) && precio(p) > 0)
			.sorted(Comparator.comparingInt(Inmobiliaria::precio).thenComparing(Plano.Parcela::id)).toList();
	}

	/** Por cuánto se vende ahora mismo, o 0. */
	static int precio(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		return t == null ? 0 : t.venta;
	}

	// --- Vender -----------------------------------------------------------------------------------------------

	static String impideVender(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null || !t.dueno.equals(j.getUUID())) {
			return "Esa parcela no es tuya.";
		}
		if (p.tamano() == Plano.Tamano.PEQUENA) {
			return "Solo se venden las parcelas medianas y grandes.";
		}
		if (t.conCupones) {
			return "La parcela " + p.id() + " se consiguió con cupones y no se puede vender.";
		}
		if (t.porVaciar) {
			return "La parcela " + p.id() + " todavía se está vaciando.";
		}
		return Economia.veterano(j) ? null : "Podrás vender parcelas cuando lleves " + Economia.HORAS + " horas de juego.";
	}

	/** Pone en venta la parcela o cambia su precio. */
	static void poner(ServerPlayer j, Plano.Parcela p, String escrito) {
		String cifras = escrito.toLowerCase().replaceAll("monedas?|[.\\s\\u00A0]", "");
		int min = minimo(j, p.tamano()), max = maximo(j, p.tamano());
		int precio = cifras.matches("\\d{1,6}") ? Integer.parseInt(cifras) : 0;
		if (impideVender(j, p) != null || precio < min || precio > max) {
			Ventanas.vender(j, p, min == max ? "Por ahora solo puedes venderla por ¤" + Texto.numero(max) + "." : "El precio debe ser un número entre ¤" + Texto.numero(min) + " y ¤" + Texto.numero(max) + ".");
			return;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (!t.creativa) {
			Mudanza.hacer(j, p); // Al venderse puede no estar: lo que guardaba en ella se le da ahora.
		}
		boolean nueva = t.venta == 0;
		t.venta = precio;
		Parcelas.guardar();
		rotular(p);
		sonar(j);
		j.sendSystemMessage(
			Texto.aviso("&aTu parcela " + p.id() + " está en venta por &e¤" + Texto.numero(precio) + "&f. Recibirás &e¤" + Texto.numero(cobra(precio)) + " &fcuando alguien la compre. ")
				.append(Texto.boton("&e[Ver la oferta]", "/inmobiliaria ver " + p.id(), "&7Cambia el precio o retírala de la venta"))
		);
		if (nueva && !Long.valueOf(Economia.hoy()).equals(ANUNCIADOS.put(j.getUUID(), Economia.hoy()))) {
			for (ServerPlayer otro : CalvosCraft.servidor().getPlayerList().getPlayers()) {
				if (otro != j && Sesion.iniciada(otro)) {
					otro.sendSystemMessage(
						Texto.aviso("&b" + j.getGameProfile().name() + " &fvende una parcela " + p.tamano().nombre + " en el " + Zona.de(p).nombre + " por &e¤" + Texto.numero(precio) + "&f. ")
							.append(Texto.boton("&e[Ver la oferta]", "/inmobiliaria ver " + p.id(), "&7Consulta sus datos y cómprala"))
					);
				}
			}
		}
	}

	static void retirar(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null || !t.dueno.equals(j.getUUID()) || t.venta == 0) {
			j.sendSystemMessage(Texto.aviso("&cNo tienes en venta la parcela " + p.id() + "."));
			return;
		}
		t.venta = 0;
		Parcelas.guardar();
		rotular(p);
		j.sendSystemMessage(Texto.aviso("&aHas retirado de la venta tu parcela " + p.id() + "."));
	}

	// --- Comprar ----------------------------------------------------------------------------------------------

	/** Por qué no puede comprarla ahora mismo, o null si puede. No cuenta si le llegan las monedas. */
	static String impideComprar(ServerPlayer j, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null || t.venta == 0 || !Obras.disponible(p)) {
			return "Esa parcela ya no está en venta.";
		}
		if (t.dueno.equals(j.getUUID())) {
			return "Esa parcela ya es tuya.";
		}
		if (!Economia.veterano(j)) {
			return "Podrás comprar parcelas a otros jugadores cuando lleves " + Economia.HORAS + " horas de juego.";
		}
		String turno = Parcelas.turno(j.getUUID(), p.tamano());
		return turno == null ? null : turno.replaceAll("&.", "");
	}

	/** Por qué ese precio se aleja demasiado del de la ciudad para alguno de los dos, o null (ver Traspasos). */
	static String limite(ServerPlayer j, Plano.Parcela p) {
		int precio = precio(p), valor = p.tamano().precio;
		if (precio != valor && !Antiguedad.cumple(j.getUUID())) {
			return "Por ahora solo puedes pagar ¤" + Texto.numero(valor) + ".";
		}
		if (precio != valor && !Antiguedad.cumple(Parcelas.titulo(p.id()).dueno)) {
			return "Ahora mismo no se puede comprar a ese precio.";
		}
		if (Traspasos.impideVenta(Parcelas.titulo(p.id()).dueno, j.getUUID(), precio, valor) == null) {
			return null;
		}
		return precio < valor ? "Ahora mismo no se puede comprar a ese precio."
			: "Por ahora puedes pagar ¤" + Texto.numero(valor + Traspasos.margen(j.getUUID())) + " como máximo.";
	}

	/** Todo se comprueba aquí otra vez: desde que se abrió la ventana puede haber cambiado. @param visto el precio que ha aceptado. @return por qué no se ha podido, o null si ya es suya */
	static String comprar(ServerPlayer j, Plano.Parcela p, int visto) {
		String impide = impideComprar(j, p);
		if (impide != null) {
			return impide;
		}
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		int precio = t.venta;
		if (precio != visto) {
			return "El precio ha cambiado: ahora cuesta ¤" + Texto.numero(precio) + ".";
		}
		if (Parcelas.cuenta(j.getUUID()).monedas < precio) {
			return "No tienes monedas suficientes.";
		}
		String limite = limite(j, p);
		if (limite != null) {
			return limite;
		}
		UUID vende = t.dueno;
		String nombre = j.getGameProfile().name(), quien = Parcelas.nombre(vende);
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(vende);
		String aviso = "&a" + nombre + " ha comprado tu parcela " + p.id() + ", la " + p.tamano().nombre + ": &e+¤" + Texto.numero(cobra(precio));
		Parcelas.recordar(j.getUUID(), nombre);
		Parcelas.vender(p, j.getUUID(), precio, cobra(precio), otro == null ? aviso : null);
		Buzon.dejar(vende, "venta", nombre + " ha comprado tu parcela", "Parcela " + p.id() + " · ¤" + Texto.numero(cobra(precio)), "/parcela lista");
		desalojar(p);
		Vaciado.encolar(p);
		rotular(p);
		if (otro != null) {
			otro.sendSystemMessage(Texto.aviso(aviso));
			sonar(otro);
		}
		sonar(j);
		j.sendSystemMessage(Texto.aviso("&a¡La parcela " + p.id() + " es tuya! &fSe está vaciando. Recibirás un aviso cuando puedas construir."));
		Discord.ivy("🏠 **" + nombre + "** ha comprado la parcela " + p.tamano().nombre + " de **" + quien + "**");
		return null;
	}

	/** Las personas y las mascotas salen a la puerta antes de que se borre todo. */
	static void desalojar(Plano.Parcela p) {
		ServerLevel nivel = Comandos.ciudad();
		BlockPos fuera = p.entrada();
		AABB zona = new AABB(p.minX(), nivel.getMinY(), p.minZ(), p.maxX() + 1, nivel.getMaxY() + 1, p.maxZ() + 1);
		for (Entity e : nivel.getEntitiesOfClass(Entity.class, zona, e -> e instanceof OwnableEntity m && m.getOwnerReference() != null && Obra.deFuera(e))) {
			e.stopRiding();
			e.teleportTo(fuera.getX() + 0.5, fuera.getY(), fuera.getZ() + 0.5);
		}
		for (ServerPlayer j : List.copyOf(CalvosCraft.servidor().getPlayerList().getPlayers())) {
			if (j.level() == nivel && Plano.zona(j.getBlockX(), j.getBlockZ()) == p.id()) {
				j.stopRiding();
				Comandos.ir(j, p);
			}
			Obra.revisar(j); // Quien construía en ella deja el modo creativo, también si estaba asomado a la calle.
		}
	}

	/** Al terminar de vaciarse cualquier parcela, vendida o abandonada. */
	static void vaciada(ServerLevel nivel, Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		if (t == null || !t.porVaciar) {
			rotular(p);
			return;
		}
		t.porVaciar = false;
		Parcelas.guardar();
		rotular(p);
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(t.dueno);
		if (j != null) {
			j.sendSystemMessage(Texto.aviso("&aTu parcela " + p.id() + " está lista para construir. ").append(Texto.boton("&e[Ir a la parcela]", "/parcela visitar " + p.id(), "&7Es " + p.tamano().nombre + ", de " + p.lado() + "×" + p.lado())));
		}
	}

	/** Si el servidor se cerró de golpe con alguna a medio vaciar. */
	public static void reanudar() {
		Plano.PARCELAS.stream().filter(p -> Parcelas.titulo(p.id()) != null && Parcelas.titulo(p.id()).porVaciar).forEach(Vaciado::encolar);
	}

	/** La placa de la entrada. */
	private static void rotular(Plano.Parcela p) {
		Parcelas.Titulo t = Parcelas.titulo(p.id());
		Entradas.escribir(Comandos.ciudad(), p, t == null ? null : Parcelas.nombre(t.dueno));
	}

	private static void sonar(ServerPlayer j) {
		j.level().playSound(null, j.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 1.3F);
	}
}
