package realms.core.internal.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.StringReader;

/** A single whitespace-delimited token, which unlike a word may contain ':' for {@code realm:dimension}. */
final class RealmTargetArgument implements ArgumentType<String> {
	public static RealmTargetArgument target() {
		return new RealmTargetArgument();
	}

	@Override
	public String parse(StringReader reader) {
		int start = reader.getCursor();
		while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
			reader.skip();
		}
		return reader.getString().substring(start, reader.getCursor());
	}
}
