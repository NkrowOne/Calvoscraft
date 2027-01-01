package gg.calvos.craft.red;

import com.google.common.collect.Interner;
import com.google.common.collect.Interners;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import org.cloudburstmc.nbt.NbtList;
import org.cloudburstmc.nbt.NbtMap;
import org.cloudburstmc.nbt.NbtMapBuilder;

/**
 * Geyser guarda la descripción de cada bloque una vez por cada versión de Bedrock que admite, y la de los bloques propios
 * (muebles, cabezas), además, una vez por cada forma: más de cien megas de datos idénticos. Como no se modifican nunca,
 * aquí los iguales pasan a ser el mismo objeto.
 */
public final class UnaCopia {
	private static final Interner<Object> VISTOS = Interners.newWeakInterner();

	private UnaCopia() {
	}

	public static NbtMap de(NbtMap datos) {
		return (NbtMap) unica(datos);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private static Object unica(Object valor) {
		if (valor instanceof NbtMap mapa) {
			if (mapa.isEmpty()) {
				return NbtMap.EMPTY;
			}
			NbtMapBuilder igual = NbtMap.builder();
			for (Map.Entry<String, Object> e : mapa.entrySet()) {
				igual.put((String) VISTOS.intern(e.getKey()), unica(e.getValue()));
			}
			NbtMap hecho = igual.build();
			NbtMap visto = (NbtMap) VISTOS.intern(hecho);
			return visto == hecho || mismoOrden(visto.entrySet().iterator(), hecho.entrySet().iterator()) ? visto : hecho;
		}
		if (valor instanceof NbtList lista) {
			List<Object> iguales = new ArrayList<>(lista.size());
			for (Object v : lista) {
				iguales.add(unica(v));
			}
			NbtList hecha = new NbtList(lista.getType(), iguales);
			NbtList vista = (NbtList) VISTOS.intern(hecha);
			return vista == hecha || mismoOrden(vista.iterator(), hecha.iterator()) ? vista : hecha;
		}
		// Textos y números. Las listas de bytes y de enteros no: dos iguales no se reconocen entre sí.
		return valor instanceof String || valor instanceof Number ? VISTOS.intern(valor) : valor;
	}

	/**
	 * Dos descripciones con los mismos datos cuentan como iguales aunque los lleven en otro orden, y a Bedrock se le envían
	 * en ese orden. Solo se comparte la que además los tiene en el mismo, también por dentro: así recibe lo mismo, byte a byte.
	 */
	private static boolean mismoOrden(Iterator<?> vista, Iterator<?> hecha) {
		while (vista.hasNext() && hecha.hasNext()) {
			Object a = vista.next();
			Object b = hecha.next();
			if (a instanceof Map.Entry<?, ?> x && b instanceof Map.Entry<?, ?> y) {
				if (!x.getKey().equals(y.getKey())) {
					return false;
				}
				a = x.getValue();
				b = y.getValue();
			}
			// Lo de dentro ya ha pasado por aquí: si es igual y con el mismo orden, es el mismo objeto.
			if (a != b && (a instanceof NbtMap || a instanceof NbtList)) {
				return false;
			}
		}
		return !vista.hasNext() && !hecha.hasNext();
	}
}
