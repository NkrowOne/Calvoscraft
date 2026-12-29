package rodaje.cliente;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Línea directa con el servidor de rodaje. */
final class Enlace {
	private Socket s;
	private BufferedReader in;
	private PrintWriter out;

	private void abrir() throws IOException {
		if (s == null || s.isClosed()) {
			s = new Socket(InetAddress.getLoopbackAddress(), Integer.getInteger("rodaje.puerto", 25599));
			s.setTcpNoDelay(true);
			in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
			out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8);
		}
	}

	JsonElement pedir(String q, Object v) throws IOException {
		abrir();
		JsonObject o = new JsonObject();
		o.addProperty("q", q);
		o.add("v", new Gson().toJsonTree(v));
		out.println(o);
		String l = in.readLine();
		if (l == null) {
			s.close();
			throw new IOException("El servidor de rodaje ha colgado");
		}
		JsonObject r = JsonParser.parseString(l).getAsJsonObject();
		if (r.has("error")) {
			throw new IOException(r.get("error").getAsString());
		}
		return r.get("ok");
	}

	void tic() {
		out.println("{\"q\":\"tic\"}");
	}
}
