package gg.calvos.craft.juego;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import gg.calvos.craft.CalvosCraft;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.StringUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;

/** «Se busca»: un jugador paga por la derrota de otro y lo cobra quien la consiga fuera de la muralla. Sigue las normas de {@code /pagar}: quien paga y quien cobra cumplen {@link Antiguedad}, y cuenta en sus límites. */
public final class SeBusca {
	static final int MINIMO = 50;
	/** Lo que puede haber como mucho por una misma persona: lo mismo que se puede recibir en un día. */
	static final int TOPE = Comandos.RECIBIR_AL_DIA;
	static final int DIAS = 7;

	/** Lo que ha puesto uno. @param dia cuándo */
	record Oferta(UUID de, int monedas, long dia) {
	}

	/** Se guarda en la cuenta de a quien se busca. */
	static final class Cartel {
		/** Su aspecto, para verle la cara aunque no esté conectado. */
		String cara;
		List<Oferta> ofertas = new ArrayList<>();
	}

	private SeBusca() {
	}

	/** Lo que cobra quien lo consigue: una de cada diez monedas se queda en la ciudad. */
	static int cobra(int pagadas) {
		return pagadas * 9 / 10;
	}

	static int pagado(UUID id) {
		Cartel c = Parcelas.cuenta(id).cartel;
		return c == null ? 0 : c.ofertas.stream().mapToInt(Oferta::monedas).sum();
	}

	/** A quienes se busca, de más a menos. */
	static List<UUID> buscados() {
		return Parcelas.conCartel().stream().sorted(Comparator.<UUID>comparingInt(id -> -pagado(id)).thenComparing(id -> id)).toList();
	}

	/** Lo que se le dice a quien todavía no puede ofrecer recompensas. */
	static String nuevo(ServerPlayer j) {
		return "Podrás hacerlo " + Antiguedad.plazo(j.getUUID(), true) + ".";
	}

	/** Por qué no puede pagar por él, o null si puede. */
	static String impide(ServerPlayer j, UUID id, int n) {
		if (id.equals(j.getUUID())) {
			return "No puedes ofrecer una recompensa por ti.";
		}
		if (!Antiguedad.cumple(j.getUUID())) {
			return nuevo(j);
		}
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		if (Parcelas.cuenta(id).cartel == null) {
			if (otro == null) {
				return Parcelas.nombre(id) + " no está en el servidor ahora mismo.";
			}
			if (!Economia.veterano(otro)) {
				return Parcelas.nombre(id) + " acaba de llegar al servidor. Elige a otra persona.";
			}
		}
		int cabe = TOPE - pagado(id), hoy = Comandos.ENVIAR_AL_DIA - Parcelas.enviadoHoy(j.getUUID());
		return n > cabe ? cabe < MINIMO ? "La recompensa por " + Parcelas.nombre(id) + " ya no puede subir más." : "Puedes añadir hasta ¤" + cabe + "."
			: n > hoy ? hoy <= 0 ? "Hoy ya no puedes ofrecer más." : "Hoy puedes ofrecer hasta ¤" + hoy + " más."
			: n > Parcelas.cuenta(j.getUUID()).monedas ? Compras.leFaltan(j, n) + "." : Traspasos.impide(j.getUUID(), n);
	}

	/** @return si se ha puesto; antes hay que mirar {@link #impide} */
	static boolean ofrecer(ServerPlayer j, UUID id, int n) {
		if (impide(j, id, n) != null || !Parcelas.pagar(j.getUUID(), n, null)) {
			return false;
		}
		Parcelas.apuntarEnviado(j.getUUID(), n);
		Traspasos.sale(j.getUUID(), n);
		ServerPlayer otro = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		Parcelas.cambiar(id, c -> {
			if (c.cartel == null) {
				c.cartel = new Cartel();
			}
			if (otro != null) {
				c.cartel.cara = otro.getGameProfile().properties().get("textures").stream().findFirst().map(Property::value).orElse(null);
			}
			c.cartel.ofertas.add(new Oferta(j.getUUID(), n, Economia.hoy()));
		});
		anunciar(id, "&6Se busca a &f" + Parcelas.nombre(id) + "&6. &fHay &e¤" + cobra(pagado(id)) + " &fpara quien gane el combate. Paga " + j.getGameProfile().name() + ". ");
		return true;
	}

	/** Alguien ha ganado el combate: cobra hasta donde se puede recibir en un día y lo demás sigue en el cartel. */
	static void cobrar(ServerPlayer j, ServerPlayer victima) {
		UUID id = victima.getUUID();
		if (Parcelas.cuenta(id).cartel == null) {
			return;
		}
		if (!Antiguedad.cumple(j.getUUID())) {
			j.sendSystemMessage(Texto.aviso("&fTodavía no puedes cobrar recompensas. Podrás hacerlo &e" + Antiguedad.plazo(j.getUUID(), true) + "&f."));
			return;
		}
		int cabe = Comandos.RECIBIR_AL_DIA - Parcelas.recibidoHoy(j.getUUID()), pagadas = 0;
		List<Oferta> quedan = new ArrayList<>();
		for (Oferta o : Parcelas.cuenta(id).cartel.ofertas) {
			// Lo suyo no se lo puede cobrar: sería recuperarlo sin que nadie haya ganado nada.
			if (o.de.equals(j.getUUID()) || cobra(pagadas + o.monedas) > cabe) {
				quedan.add(o);
			} else {
				pagadas += o.monedas;
			}
		}
		if (pagadas == 0) {
			j.sendSystemMessage(Texto.aviso(cabe < cobra(MINIMO) ? "&fHoy ya no puedes cobrar más recompensas." : "&fNo puedes cobrar una recompensa que has ofrecido tú."));
			return;
		}
		int cobra = cobra(pagadas), comision = pagadas - cobra;
		Parcelas.cambiar(id, c -> {
			c.cartel.ofertas = quedan;
			if (quedan.isEmpty()) {
				c.cartel = null;
			}
		});
		Parcelas.apuntarRecibido(j.getUUID(), cobra);
		Traspasos.entra(j.getUUID(), cobra);
		Parcelas.cambiar(j.getUUID(), c -> {
			c.monedas += cobra;
			Parcelas.anotar("Comisión de «Se busca»", -comision);
		});
		Mercado.asentar(j);
		Misiones.sonar(j, SoundEvents.PLAYER_LEVELUP, 0.7F, 1);
		anunciar(id, "&a&f" + j.getGameProfile().name() + " cobra &e¤" + cobra + " &fpor ganar a " + Parcelas.nombre(id) + ". ");
	}

	/** Lo que nadie ha cobrado en una semana vuelve a quien lo pagó. */
	public static void tick(MinecraftServer servidor) {
		if (servidor.getTickCount() % 1200 != 600) {
			return;
		}
		for (UUID id : Parcelas.conCartel()) {
			List<Oferta> viejas = Parcelas.cuenta(id).cartel.ofertas.stream().filter(o -> o.dia + DIAS <= Economia.hoy()).toList();
			if (viejas.isEmpty()) {
				continue;
			}
			Parcelas.cambiar(id, c -> {
				c.cartel.ofertas.removeAll(viejas);
				if (c.cartel.ofertas.isEmpty()) {
					c.cartel = null;
				}
			});
			for (Oferta o : viejas) {
				Parcelas.cambiar(o.de, c -> c.monedas += o.monedas);
				Traspasos.entra(o.de, o.monedas);
				ServerPlayer suyo = servidor.getPlayerList().getPlayer(o.de);
				if (suyo != null) {
					suyo.sendSystemMessage(Texto.aviso("&fNadie ha cobrado tu recompensa por " + Parcelas.nombre(id) + ". Recuperas &e¤" + o.monedas));
				}
			}
		}
	}

	/** @param por a quien le afecta: lo lee aunque haya silenciado los avisos de otros jugadores */
	private static void anunciar(UUID por, String texto) {
		var aviso = Texto.aviso(texto).append(Texto.boton("&a[Ver]", "/sebusca", "&7Todas las recompensas"));
		ServerPlayer suyo = CalvosCraft.servidor().getPlayerList().getPlayer(por);
		if (suyo != null && Sesion.iniciada(suyo)) {
			suyo.sendSystemMessage(aviso);
		}
		Notificaciones.aTodos(Notificaciones.Tipo.JUGADORES, aviso, p -> p != suyo);
	}

	/** Su cabeza, también si no está conectado. */
	static ItemStack cabeza(UUID id) {
		ItemStack i = new ItemStack(Items.PLAYER_HEAD);
		ServerPlayer j = CalvosCraft.servidor().getPlayerList().getPlayer(id);
		Cartel c = Parcelas.cuenta(id).cartel;
		String nombre = Parcelas.nombre(id);
		GameProfile p = j != null ? j.getGameProfile() // Con un nombre que Minecraft no admita, quien abriese el menú perdería la conexión.
			: new GameProfile(id, StringUtil.isValidPlayerName(nombre) ? nombre : "", c == null || c.cara == null ? PropertyMap.EMPTY : new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", c.cara))));
		i.set(DataComponents.PROFILE, ResolvableProfile.createResolved(p));
		return i;
	}
}
