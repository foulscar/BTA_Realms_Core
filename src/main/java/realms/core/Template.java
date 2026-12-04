package realms.core;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import realms.core.internal.template.RealmTemplateManager;

import java.io.IOException;
import java.util.List;
import java.util.Objects;

/** A template that realms are created from: a handle by {@link TemplateId} to a template stored on the server. */
public final class Template {
	/** The built-in template that generates fresh worlds. */
	public static final Template DEFAULT = new Template(TemplateId.DEFAULT);

	private final TemplateId id;

	private Template(TemplateId id) {
		this.id = id;
	}

	@NotNull
	public static Template of(@NotNull TemplateId id) {
		return new Template(Objects.requireNonNull(id));
	}

	/** Every loadable template, {@link #DEFAULT} first. */
	@NotNull
	public static List<Template> list() throws IOException {
		return RealmTemplateManager.listTemplates().stream().map(id -> of(TemplateId.of(id))).toList();
	}

	@NotNull
	public TemplateId getId() {
		return id;
	}

	public boolean exists() {
		return RealmTemplateManager.templateExists(id.value());
	}

	/** Creates this template as a copy of the source; a null source copies {@link #DEFAULT}. */
	public void create(@Nullable Template source) throws IOException {
		RealmTemplateManager.createTemplate(id.value(), (source == null ? DEFAULT : source).id.value());
		RealmTemplateManager.publishTemplate(id.value());
	}

	/** Edits a template flag, as {@code /realms template set} does. */
	public void setFlag(@NotNull String key, @NotNull String value) throws IOException {
		RealmTemplateManager.setMetadata(id.value(), key, value);
	}

	/** Adds an empty custom dimension, based on a BTA dimension. A null world type uses the base's own. */
	public void addDimension(@NotNull String dimensionId, int baseDimensionId, @Nullable String worldType) throws IOException {
		RealmTemplateManager.addDimension(id.value(), dimensionId, baseDimensionId, worldType);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof Template template && id.equals(template.id);
	}

	@Override
	public int hashCode() {
		return id.hashCode();
	}

	@Override
	public String toString() {
		return id.toString();
	}
}
