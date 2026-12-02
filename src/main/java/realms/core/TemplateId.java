package realms.core;

import realms.core.internal.realm.RealmRegistry;
import realms.core.internal.template.RealmTemplateManager;

/** The ID of a template: letters, digits, dots, dashes and underscores. An invalid ID cannot be constructed. */
public record TemplateId(String value) {
	/** The built-in template that generates fresh worlds. */
	public static final TemplateId DEFAULT = new TemplateId(RealmTemplateManager.DEFAULT_TEMPLATE);

	public TemplateId {
		RealmRegistry.validateTemplateId(value);
	}

	public static TemplateId of(String value) {
		return new TemplateId(value);
	}

	@Override
	public String toString() {
		return value;
	}
}
