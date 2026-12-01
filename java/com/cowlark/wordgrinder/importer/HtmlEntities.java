/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

/**
 * The named and numeric entities supported by Lua's HTML importer.
 */
final class HtmlEntities
{
    static String decode(String entity)
    {
        /* Decode numeric references separately so supplementary characters survive. */
        if (entity.startsWith("&#"))
        {
            boolean hex = entity.startsWith("&#x") || entity.startsWith("&#X");
            try
            {
                int codePoint = Integer.parseInt(entity.substring(hex ? 3 : 2, entity.length() - 1), hex ? 16 : 10);
                if (Character.isValidCodePoint(codePoint) && !Character.isISOControl(codePoint)
                        && (codePoint < Character.MIN_SURROGATE || codePoint > Character.MAX_SURROGATE))
                    return new String(Character.toChars(codePoint));
            }
            catch (NumberFormatException e)
            {
                /* Ignore out-of-range numeric references. */
            }
            return "";
        }

        /* Some of these space constants are magic. Edit with care. */
        return switch (entity)
        {
            case "&amp;" -> "&";
            case "&gt;" -> ">";
            case "&lt;" -> "<";
            case "&quot;" -> "\"";
            case "&acute;" -> "´";
            case "&cedil;" -> "¸";
            case "&circ;" -> "ˆ";
            case "&macr;" -> "¯";
            case "&middot;" -> "·";
            case "&tilde;" -> "˜";
            case "&uml;" -> "¨";
            case "&Aacute;" -> "Á";
            case "&aacute;" -> "á";
            case "&Acirc;" -> "Â";
            case "&acirc;" -> "â";
            case "&AElig;" -> "Æ";
            case "&aelig;" -> "æ";
            case "&Agrave;" -> "À";
            case "&agrave;" -> "à";
            case "&Aring;" -> "Å";
            case "&aring;" -> "å";
            case "&Atilde;" -> "Ã";
            case "&atilde;" -> "ã";
            case "&Auml;" -> "Ä";
            case "&auml;" -> "ä";
            case "&Ccedil;" -> "Ç";
            case "&ccedil;" -> "ç";
            case "&Eacute;" -> "É";
            case "&eacute;" -> "é";
            case "&Ecirc;" -> "Ê";
            case "&ecirc;" -> "ê";
            case "&Egrave;" -> "È";
            case "&egrave;" -> "è";
            case "&ETH;" -> "Ð";
            case "&eth;" -> "ð";
            case "&Euml;" -> "Ë";
            case "&euml;" -> "ë";
            case "&Iacute;" -> "Í";
            case "&iacute;" -> "í";
            case "&Icirc;" -> "Î";
            case "&icirc;" -> "î";
            case "&Igrave;" -> "Ì";
            case "&igrave;" -> "ì";
            case "&Iuml;" -> "Ï";
            case "&iuml;" -> "ï";
            case "&Ntilde;" -> "Ñ";
            case "&ntilde;" -> "ñ";
            case "&Oacute;" -> "Ó";
            case "&oacute;" -> "ó";
            case "&Ocirc;" -> "Ô";
            case "&ocirc;" -> "ô";
            case "&OElig;" -> "Œ";
            case "&oelig;" -> "œ";
            case "&Ograve;" -> "Ò";
            case "&ograve;" -> "ò";
            case "&Oslash;" -> "Ø";
            case "&oslash;" -> "ø";
            case "&Otilde;" -> "Õ";
            case "&otilde;" -> "õ";
            case "&Ouml;" -> "Ö";
            case "&ouml;" -> "ö";
            case "&Scaron;" -> "Š";
            case "&scaron;" -> "š";
            case "&szlig;" -> "ß";
            case "&THORN;" -> "Þ";
            case "&thorn;" -> "þ";
            case "&Uacute;" -> "Ú";
            case "&uacute;" -> "ú";
            case "&Ucirc;" -> "Û";
            case "&ucirc;" -> "û";
            case "&Ugrave;" -> "Ù";
            case "&ugrave;" -> "ù";
            case "&Uuml;" -> "Ü";
            case "&uuml;" -> "ü";
            case "&Yacute;" -> "Ý";
            case "&yacute;" -> "ý";
            case "&yuml;" -> "ÿ";
            case "&Yuml;" -> "Ÿ";
            case "&cent;" -> "¢";
            case "&curren;" -> "¤";
            case "&euro;" -> "€";
            case "&pound;" -> "£";
            case "&yen;" -> "¥";
            case "&brvbar;" -> "¦";
            case "&bull;" -> "•";
            case "&copy;" -> "©";
            case "&dagger;" -> "†";
            case "&Dagger;" -> "‡";
            case "&frasl;" -> "⁄";
            case "&hellip;" -> "…";
            case "&iexcl;" -> "¡";
            case "&image;" -> "ℑ";
            case "&iquest;" -> "¿";
            case "&lrm;" -> "";
            case "&mdash;" -> "—";
            case "&ndash;" -> "–";
            case "&not;" -> "¬";
            case "&oline;" -> "‾";
            case "&ordf;" -> "ª";
            case "&ordm;" -> "º";
            case "&para;" -> "¶";
            case "&permil;" -> "‰";
            case "&prime;" -> "′";
            case "&Prime;" -> "″";
            case "&real;" -> "ℜ";
            case "&reg;" -> "®";
            case "&rlm;" -> "";
            case "&sect;" -> "§";
            case "&shy;" -> "­";
            case "&sup1;" -> "¹";
            case "&trade;" -> "™";
            case "&weierp;" -> "℘";
            case "&bdquo;" -> "„";
            case "&laquo;" -> "«";
            case "&ldquo;" -> "“";
            case "&lsaquo;" -> "‹";
            case "&lsquo;" -> "‘";
            case "&raquo;" -> "»";
            case "&rdquo;" -> "”";
            case "&rsaquo;" -> "›";
            case "&rsquo;" -> "’";
            case "&sbquo;" -> "‚";
            case "&emsp;" -> " ";
            case "&ensp;" -> " ";
            case "&nbsp;" -> " ";
            case "&thinsp;" -> " ";
            case "&zwj;" -> "‍";
            case "&zwnj;" -> "‌";
            case "&deg;" -> "°";
            case "&divide;" -> "÷";
            case "&frac12;" -> "½";
            case "&frac14;" -> "¼";
            case "&frac34;" -> "¾";
            case "&ge;" -> "≥";
            case "&le;" -> "≤";
            case "&minus;" -> "−";
            case "&sup2;" -> "²";
            case "&sup3;" -> "³";
            case "&times;" -> "×";
            case "&alefsym;" -> "ℵ";
            case "&and;" -> "∧";
            case "&ang;" -> "∠";
            case "&asymp;" -> "≈";
            case "&cap;" -> "∩";
            case "&cong;" -> "≅";
            case "&cup;" -> "∪";
            case "&empty;" -> "∅";
            case "&equiv;" -> "≡";
            case "&exist;" -> "∃";
            case "&fnof;" -> "ƒ";
            case "&forall;" -> "∀";
            case "&infin;" -> "∞";
            case "&int;" -> "∫";
            case "&isin;" -> "∈";
            case "&lang;" -> "〈";
            case "&lceil;" -> "⌈";
            case "&lfloor;" -> "⌊";
            case "&lowast;" -> "∗";
            case "&micro;" -> "µ";
            case "&nabla;" -> "∇";
            case "&ne;" -> "≠";
            case "&ni;" -> "∋";
            case "&notin;" -> "∉";
            case "&nsub;" -> "⊄";
            case "&oplus;" -> "⊕";
            case "&or;" -> "∨";
            case "&otimes;" -> "⊗";
            case "&part;" -> "∂";
            case "&perp;" -> "⊥";
            case "&plusmn;" -> "±";
            case "&prod;" -> "∏";
            case "&prop;" -> "∝";
            case "&radic;" -> "√";
            case "&rang;" -> "〉";
            case "&rceil;" -> "⌉";
            case "&rfloor;" -> "⌋";
            case "&sdot;" -> "⋅";
            case "&sim;" -> "∼";
            case "&sub;" -> "⊂";
            case "&sube;" -> "⊆";
            case "&sum;" -> "∑";
            case "&sup;" -> "⊃";
            case "&supe;" -> "⊇";
            case "&there4;" -> "∴";
            case "&Alpha;" -> "Α";
            case "&alpha;" -> "α";
            case "&Beta;" -> "Β";
            case "&beta;" -> "β";
            case "&Chi;" -> "Χ";
            case "&chi;" -> "χ";
            case "&Delta;" -> "Δ";
            case "&delta;" -> "δ";
            case "&Epsilon;" -> "Ε";
            case "&epsilon;" -> "ε";
            case "&Eta;" -> "Η";
            case "&eta;" -> "η";
            case "&Gamma;" -> "Γ";
            case "&gamma;" -> "γ";
            case "&Iota;" -> "Ι";
            case "&iota;" -> "ι";
            case "&Kappa;" -> "Κ";
            case "&kappa;" -> "κ";
            case "&Lambda;" -> "Λ";
            case "&lambda;" -> "λ";
            case "&Mu;" -> "Μ";
            case "&mu;" -> "μ";
            case "&Nu;" -> "Ν";
            case "&nu;" -> "ν";
            case "&Omega;" -> "Ω";
            case "&omega;" -> "ω";
            case "&Omicron;" -> "Ο";
            case "&omicron;" -> "ο";
            case "&Phi;" -> "Φ";
            case "&phi;" -> "φ";
            case "&Pi;" -> "Π";
            case "&pi;" -> "π";
            case "&piv;" -> "ϖ";
            case "&Psi;" -> "Ψ";
            case "&psi;" -> "ψ";
            case "&Rho;" -> "Ρ";
            case "&rho;" -> "ρ";
            case "&Sigma;" -> "Σ";
            case "&sigma;" -> "σ";
            case "&sigmaf;" -> "ς";
            case "&Tau;" -> "Τ";
            case "&tau;" -> "τ";
            case "&Theta;" -> "Θ";
            case "&theta;" -> "θ";
            case "&thetasym;" -> "ϑ";
            case "&upsih;" -> "ϒ";
            case "&Upsilon;" -> "Υ";
            case "&upsilon;" -> "υ";
            case "&Xi;" -> "Ξ";
            case "&xi;" -> "ξ";
            case "&Zeta;" -> "Ζ";
            case "&zeta;" -> "ζ";
            case "&crarr;" -> "↵";
            case "&darr;" -> "↓";
            case "&dArr;" -> "⇓";
            case "&harr;" -> "↔";
            case "&hArr;" -> "⇔";
            case "&larr;" -> "←";
            case "&lArr;" -> "⇐";
            case "&rarr;" -> "→";
            case "&rArr;" -> "⇒";
            case "&uarr;" -> "↑";
            case "&uArr;" -> "⇑";
            case "&clubs;" -> "♣";
            case "&diams;" -> "♦";
            case "&hearts;" -> "♥";
            case "&spades;" -> "♠";
            case "&loz;" -> "◊";
            default -> "";
        };
    }
}
