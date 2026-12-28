//! Damerau-Levenshtein distance (optimal string alignment), capped at `max`.
//!
//! Adjacent letter swaps count as one edit, which is the most common typing error.

/// Returns the distance, or `max + 1` when it is certainly larger.
pub fn damerau(a: &[char], b: &[char], max: usize) -> usize {
    if a == b {
        return 0;
    }
    let (n, m) = (a.len(), b.len());
    if n.abs_diff(m) > max {
        return max + 1;
    }

    let mut prev2 = vec![0usize; m + 1];
    let mut prev: Vec<usize> = (0..=m).collect();
    let mut cur = vec![0usize; m + 1];

    for i in 1..=n {
        cur[0] = i;
        let mut row_min = i;
        for j in 1..=m {
            let cost = usize::from(a[i - 1] != b[j - 1]);
            let mut v = (prev[j] + 1).min(cur[j - 1] + 1).min(prev[j - 1] + cost);
            if i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1] {
                v = v.min(prev2[j - 2] + 1);
            }
            cur[j] = v;
            if v < row_min {
                row_min = v;
            }
        }
        if row_min > max {
            return max + 1;
        }
        std::mem::swap(&mut prev2, &mut prev);
        std::mem::swap(&mut prev, &mut cur);
    }

    prev[m].min(max + 1)
}

pub fn within(a: &[char], b: &[char], max: usize) -> bool {
    damerau(a, b, max) <= max
}

#[cfg(test)]
mod tests {
    use super::*;

    fn chars(s: &str) -> Vec<char> {
        s.chars().collect()
    }

    #[test]
    fn counts_edits() {
        assert_eq!(damerau(&chars("cat"), &chars("cat"), 2), 0);
        assert_eq!(damerau(&chars("cat"), &chars("cot"), 2), 1);
        assert_eq!(damerau(&chars("cat"), &chars("cta"), 2), 1);
        assert_eq!(damerau(&chars("cofe"), &chars("coffee"), 2), 2);
        assert_eq!(damerau(&chars("zzz"), &chars("coffee"), 2), 3);
    }
}
