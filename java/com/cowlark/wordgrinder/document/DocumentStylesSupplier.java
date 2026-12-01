package com.cowlark.wordgrinder.document;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Supplies the active editor's current paragraph style definitions.
 */
@FunctionalInterface
public interface DocumentStylesSupplier extends Supplier<Map<String, DocumentStyle>>
{
}
