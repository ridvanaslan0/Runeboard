//! Accent-, final-form- and variant-insensitive letter folding.
//!
//! The dictionary keeps its real spelling; matching uses the plain key a finger can reach.
//! Turkish dotless ı is deliberately not folded into i.

pub fn fold(c: char) -> char {
    match c {
        'à' | 'á' | 'â' | 'ã' | 'ä' | 'å' | 'ā' | 'ă' | 'ą' | 'ǎ' => 'a',
        'ç' | 'ć' | 'č' | 'ĉ' | 'ċ' => 'c',
        'ď' | 'đ' | 'ð' => 'd',
        'è' | 'é' | 'ê' | 'ë' | 'ē' | 'ĕ' | 'ė' | 'ę' | 'ě' => 'e',
        'ğ' | 'ĝ' | 'ġ' | 'ģ' => 'g',
        'ì' | 'í' | 'î' | 'ï' | 'ĩ' | 'ī' | 'ĭ' | 'į' => 'i',
        'ł' | 'ĺ' | 'ľ' | 'ļ' => 'l',
        'ñ' | 'ń' | 'ň' | 'ņ' => 'n',
        'ò' | 'ó' | 'ô' | 'õ' | 'ö' | 'ø' | 'ō' | 'ŏ' | 'ő' | 'œ' => 'o',
        'ŕ' | 'ř' | 'ŗ' => 'r',
        'ś' | 'š' | 'ş' | 'ș' | 'ŝ' => 's',
        'ť' | 'ț' | 'ţ' | 'ŧ' => 't',
        'ù' | 'ú' | 'û' | 'ü' | 'ũ' | 'ū' | 'ŭ' | 'ů' | 'ű' | 'ų' => 'u',
        'ý' | 'ÿ' | 'ŷ' => 'y',
        'ź' | 'ž' | 'ż' => 'z',
        'ß' => 's',
        'æ' => 'a',
        'þ' => 't',
        // Greek tonos and diaeresis; final sigma matches normal sigma.
        'ά' => 'α',
        'έ' => 'ε',
        'ή' => 'η',
        'ί' | 'ϊ' | 'ΐ' => 'ι',
        'ό' => 'ο',
        'ύ' | 'ϋ' | 'ΰ' => 'υ',
        'ώ' => 'ω',
        'ς' => 'σ',
        // Russian ё is commonly written as е on phones.
        'ё' => 'е',
        // Hebrew final forms.
        'ך' => 'כ',
        'ם' => 'מ',
        'ן' => 'נ',
        'ף' => 'פ',
        'ץ' => 'צ',
        // Arabic and Persian letter variants.
        'أ' | 'إ' | 'آ' | 'ٱ' => 'ا',
        'ة' => 'ه',
        'ى' => 'ي',
        'ؤ' => 'و',
        'ئ' => 'ي',
        'ی' => 'ي',
        'ک' => 'ك',
        'ۀ' => 'ه',
        other => other,
    }
}

/// Lowercase one char without allocating a string per call.
pub fn lower(c: char) -> char {
    let mut it = c.to_lowercase();
    it.next().unwrap_or(c)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn folds_accents_and_finals() {
        assert_eq!(fold('é'), 'e');
        assert_eq!(fold('ς'), 'σ');
        assert_eq!(fold('ך'), 'כ');
        assert_eq!(fold('ё'), 'е');
        // Turkish dotless ı and the dotted i stay apart.
        assert_eq!(fold('ı'), 'ı');
        assert_eq!(fold('İ'), 'İ');
    }
}
