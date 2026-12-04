<!-- Copyright (c) 2026 Ashutosh Sinha <ajsinha@gmail.com>. All rights reserved. -->
---
library: genomics
version: 1.0.0
summary: Variants, genes, cohorts, samples, association results and call-set quality as typed fragments, for research and clinical-research display only; every figure arrives as data.
fragments: 29
language: "1.3"
licence: proprietary (see LICENSE)
---

# Genomics library

Variants, genes, cohorts, samples, association results and call-set quality as typed fragments, for research and clinical-research display only; every figure arrives as data.

**Research and clinical-research display only.** This library shows what supplied data says. It gives no medical advice and states or implies no diagnosis, prognosis, treatment or action for a person: a classification is shown as the source's own label with the source and its date, and an association is a finding in the study sample. Every page ends with `genomics/research-use-note`, whose fixed wording is not a parameter. Sample identifiers are study codes: no fragment has a column for a name, a date of birth, an address or a record number, and none must be mapped to one (ages arrive as bands). Every figure (allele frequencies, p-values, effect sizes, QC rates, embeddings) arrives as data; a fragment only counts rows, takes a share of a supplied total or compares a value with a threshold parameter. All sample data in the examples is synthetic.

**Writing a page.** Column names inside a fragment use underscores (`variant_id`, `protein_pos`) because a hyphen reads as a minus in an expression; the host maps its own names at the use (`columns: { variant_id: VARIANT_ID }`). Panel ids are prefixed by fragment so two fragments never collide; using the same fragment twice on a page needs `as:` on each use. Page recipes are in `examples/pages/` at the root of the repository (`gene-overview-page`, `variant-detail-page`, `cohort-overview-page`, `association-study-page`, `qc-report-page`, `cohort-compare-page`); each ends with the research-use note. The words genomics people use and the column names real data uses are in `vocabulary.yaml`.

29 fragments, written as typed fragments (fragments are functions): local parameter and column names, the caller maps its own data and column names at the use, hermetic, events returned. Each has an example Sutra under `examples/` and a ViewModel snapshot under `goldens/`.

## Variants

### `genomics/allele-frequency-chart@1`

How frequent the variants are - a histogram of allele frequency with counts in the usual bands, very rare to common.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(af) | required. One row per variant |
| `bands` | list<number> | default [0.001, 0.01, 0.05]. The three band edges as fractions: below the first is very rare, then rare, then low frequency, from the last common |
| `log-scale` | boolean | default True. Whether the histogram bins the log10 of the frequency |
| `mark` | number | optional. One variant's frequency, marked on the histogram |
| `bins` | integer | default 30. How many bins |
| `title` | text | default 'Allele frequency spectrum'. The panel's title |

Example: `examples/allele-frequency-chart.sutra.yaml`.

### `genomics/association-manhattan-chart@1`

Association results across the genome - strength by position, grouped by chromosome, with the top hits named.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(chrom, x, neg_log10_p, variant_id, gene) | required. One row per tested variant |
| `trait` | text | required. The trait the results are for, such as Response |
| `significance` | number | default 7.3. The genome-wide line as minus log10 of the p-value (7.3 is 5e-8) |
| `suggestive` | number | default 5. The suggestive line as minus log10 of the p-value |
| `top` | integer | default 5. The most hits named in the table |
| `max-points` | integer | default 5000. The most points drawn, strongest first |

Events: `open`

Example: `examples/association-manhattan-chart.sutra.yaml`.

### `genomics/association-table@1`

Top association hits - variant, gene, trait, p-value, effect with its error and linkage, strongest first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(variant_id, p, trait, beta, se, odds_ratio, gene, chrom, pos, r2_lead) | required. One row per association test |
| `title` | text | default 'Association hits'. The panel's title |
| `top` | integer | default 25. The most hits shown |
| `significance` | number | default 5e-08. The genome-wide line as a p-value (5e-8) |

Events: `open`

Example: `examples/association-table.sutra.yaml`.

### `genomics/population-frequency-bars@1`

One variant's allele frequency in each population as bars, with allele counts where given.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(population, af, allele_count, allele_number) | required. One row per population |
| `source` | text | default ''. Where the frequencies come from, written under the bars |
| `title` | text | default 'Frequency by population'. The panel's title |

Example: `examples/population-frequency-bars.sutra.yaml`.

### `genomics/variant-calls-table@1`

The calls of one variant across samples, or of one sample across variants - genotype in words, allele fraction, depth.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(sample_id, variant_id, genotype, vaf, depth, gene) | required. One row per call |
| `by` | text | default 'variant'. Which id leads each row: variant (the samples of one variant) or sample (the variants of one sample) |
| `depth-floor` | number | default 20. The read depth below which a call is marked Low depth |
| `title` | text | default 'Calls'. The panel's title |
| `top` | integer | default 200. The most calls shown |

Events: `open`

Example: `examples/variant-calls-table.sutra.yaml`.

### `genomics/variant-card@1`

One variant at a glance - identity, gene, protein change, frequency, carriers and the source's classification and date.

| Parameter | Kind | Notes |
|---|---|---|
| `variant` | record{variant_id: text, chrom: text, pos: number, ref: text, alt: text, gene: text?, consequence: text?, impact: text?, protein_pos: number?, aa_ref: text?, aa_alt: text?, qual: number?, filter: text?, af: number?, carriers: number?, significance: text?, updated: text?, source: text?} | required. The variant: variant_id, chrom, pos, ref and alt, and optionally gene, consequence, impact, protein_pos, aa_ref, aa_alt, qual, filter, af, carriers, significance, updated (a date) and source |
| `reference-build` | text | default 'GRCh38'. The reference genome build the position uses |
| `title` | text | default 'Variant'. The card's title |

Example: `examples/variant-card.sutra.yaml`.

### `genomics/variant-classification-timeline@1`

How a source's classification of one variant changed over time - each dated label in date order, with its source.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(date, significance, source, note) | required. One row per classification record |
| `title` | text | default 'Classification history'. The panel's title |

Example: `examples/variant-classification-timeline.sutra.yaml`.

### `genomics/variant-consequence-bars@1`

How many variants of each consequence - missense, stop gained, frameshift - as ranked bars, with the high-impact share.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(consequence, impact) | required. One row per variant |
| `title` | text | default 'Variant consequences'. The panel's title |
| `top` | integer | default 10. The most bars drawn |

Events: `open`

Example: `examples/variant-consequence-bars.sutra.yaml`.

### `genomics/variant-significance-tiles@1`

Counts of variants by the source's classification (pathogenic to benign), with the source and its date.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(significance) | required. One row per variant |
| `source` | text | required. Who made the classifications, such as ClinVar |
| `as-of` | text | optional. The date of the classifications, as you want it written |
| `classes` | list<text> | default ['Pathogenic', 'Likely pathogenic', 'Uncertain significance', 'Likely benign', 'Benign', 'Conflicting classifications']. The classes to show, in order, written exactly as the source writes them |
| `title` | text | default 'Classifications'. The heading over the tiles |

Example: `examples/variant-significance-tiles.sutra.yaml`.

### `genomics/variant-table@1`

Variants as a searchable table - location, change, gene, consequence, impact, frequency and the source's classification.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(variant_id, chrom, pos, ref, alt, gene, consequence, impact, af, carriers, significance, filter) | required. One row per variant |
| `title` | text | default 'Variants'. The panel's title |
| `sort-by` | text | default 'position'. The order, one of position, frequency or impact: position along the genome, allele frequency (rarest first) or impact (most damaging first) |
| `top` | integer | default 200. The most rows shown |
| `rarer-than` | number | optional. Show only variants with a frequency at or below this fraction (0.01 is one per cent) |

Events: `open`

Example: `examples/variant-table.sutra.yaml`.

## Genes

### `genomics/copy-number-chart@1`

Copy-number segments by sample - how many gains and losses of each kind, and each segment with its call in words.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(sample_id, chrom, start, end, copy_number, call, gene) | required. One row per copy-number segment |
| `title` | text | default 'Copy-number segments'. The panel's title |
| `top` | integer | default 100. The most segments listed |

Example: `examples/copy-number-chart.sutra.yaml`.

### `genomics/gene-burden-table@1`

Genes ranked by how many samples are altered, with the share as a bar, the variant count and the study's own flag.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(gene, altered_samples, samples, variants, role, flag) | required. One row per gene |
| `cohort-size` | number | default 0. The number of samples in the cohort, the denominator when a row has no samples of its own |
| `title` | text | default 'Genes by altered samples'. The panel's title |
| `top` | integer | default 25. The most genes shown |

Example: `examples/gene-burden-table.sutra.yaml`.

### `genomics/gene-card@1`

One gene at a glance - symbol, location and strand, role, protein length, variants and the share of samples altered.

| Parameter | Kind | Notes |
|---|---|---|
| `gene` | record{gene: text, chrom: text, start: number, end: number?, strand: text?, role: text?, protein_length: number?, variants: number?, altered_samples: number?, altered_fraction: number?, flag: text?} | required. The gene: gene, chrom, start, and optionally end, strand, role, protein_length, variants, altered_samples, altered_fraction (a fraction) and flag |
| `reference-build` | text | default 'GRCh38'. The reference genome build the positions use |
| `title` | text | default 'Gene'. The card's title |

Example: `examples/gene-card.sutra.yaml`.

### `genomics/gene-impact-matrix@1`

Genes by impact class with counts in the cells - which genes carry mostly high-impact variants.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(gene, impact) | required. One row per variant |
| `title` | text | default 'Variants by gene and impact'. The panel's title |

Example: `examples/gene-impact-matrix.sutra.yaml`.

### `genomics/pathway-burden-bars@1`

Pathways ranked by the share of their genes that are altered, with supplied enrichment strength and samples beneath.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(pathway, genes, altered_genes, neg_log10_p, altered_samples) | required. One row per pathway |
| `title` | text | default 'Pathways by altered genes'. The panel's title |
| `top` | integer | default 12. The most pathways shown |

Events: `open`

Example: `examples/pathway-burden-bars.sutra.yaml`.

### `genomics/protein-variants-chart@1`

Where variants fall along a protein - position against carriers, by consequence, with domain variant counts.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(protein_pos, carriers, consequence, variant_id, label) | required. One row per variant that changes the protein |
| `domains` | table(name, from, to) | optional. One row per protein domain |
| `protein-length` | number | required. The protein's length in residues, written in the chart's caption |
| `gene` | text | default ''. The gene symbol, written in the title |
| `title` | text | default 'Variants along the protein'. The chart's title |
| `top` | integer | default 10. The most variants listed in the text alternative |

Events: `open`

Example: `examples/protein-variants-chart.sutra.yaml`.

## Cohorts and samples

### `genomics/carrier-outcome-matrix@1`

Carriers and non-carriers of a variant against an outcome group, as counts, with the supplied test result beneath.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(carrier, outcome) | required. One row per sample |
| `carrier-label` | text | default 'Carrier'. What the carrier column is, such as Carrier of HX-004928 |
| `outcome-label` | text | default 'Outcome'. What the outcome is, such as Response |
| `p` | number | optional. The p-value of the test, as supplied |
| `odds-ratio` | number | optional. The odds ratio, as supplied |
| `title` | text | default 'Carriers against outcome'. The panel's title |

Example: `examples/carrier-outcome-matrix.sutra.yaml`.

### `genomics/cohort-compare-table@1`

Two groups side by side per gene or variant - carriers and share in each, the difference and a supplied p-value.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(name, carriers_a, carriers_b, p) | required. One row per gene or variant |
| `size-a` | number | required. The number of samples in group A, the denominator of its share |
| `size-b` | number | required. The number of samples in group B, the denominator of its share |
| `label-a` | text | default 'Group A'. What group A is called |
| `label-b` | text | default 'Group B'. What group B is called |
| `title` | text | default 'Carriers by group'. The panel's title |
| `top` | integer | default 25. The most rows shown |
| `sort-by` | text | default 'difference'. The order, one of difference (largest gap first) or significance (smallest p-value first) |

Example: `examples/cohort-compare-table.sutra.yaml`.

### `genomics/cohort-tiles@1`

A cohort's headline figures - samples, variants, genes with a variant, median variants per sample, high-impact share.

| Parameter | Kind | Notes |
|---|---|---|
| `cohort` | record{cohort: text, samples: number, variants: number?, genes: number?, median_burden: number?, high_impact_share: number?, as_of: text?} | required. The cohort: cohort (its code), samples, and optionally variants, genes, median_burden, high_impact_share (a fraction) and as_of (a date) |
| `title` | text | default 'Cohort'. The heading over the tiles; the cohort's code follows it |

Example: `examples/cohort-tiles.sutra.yaml`.

### `genomics/mutation-burden-chart@1`

The distribution of variants per sample, with the cohort median and one sample marked.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(variants) | required. One row per sample |
| `mark` | number | optional. One sample's burden, marked on the histogram |
| `bins` | integer | default 20. How many bins |
| `title` | text | default 'Variants per sample'. The panel's title |

Example: `examples/mutation-burden-chart.sutra.yaml`.

### `genomics/sample-breakdown-bars@1`

Samples split by one attribute - tumour type, stage, response, population - as ranked bars, optionally split again.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(value, split) | required. One row per sample |
| `attribute-label` | text | required. What the attribute is, such as Tumour type |
| `split-label` | text | default ''. What the second attribute is, written in the cross-table's title |
| `fmt` | format | default 'amount0'. How the counts are written |
| `top` | integer | default 12. The most bars drawn |
| `title` | text | default ''. The panel's title; 'Samples by <attribute>' when not given |

Events: `open`

Example: `examples/sample-breakdown-bars.sutra.yaml`.

### `genomics/sample-card@1`

One sample at a glance - study code, cohort, attributes, variant count and QC state.

| Parameter | Kind | Notes |
|---|---|---|
| `sample` | record{sample_id: text, cohort: text?, group: text?, stage: text?, age_band: text?, sex: text?, population: text?, outcome: text?, cluster: text?, variants: number?, qc_state: text?} | required. The sample: sample_id, and optionally cohort, group, stage, age_band, sex, population, outcome, cluster, variants and qc_state |
| `title` | text | default 'Sample'. The card's title; the study code follows it |

Example: `examples/sample-card.sutra.yaml`.

### `genomics/sample-embedding-chart@1`

The supplied two-dimensional map of samples, grouped by cluster or by any attribute such as response.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(x, y, sample_id, group) | required. One row per sample |
| `group-label` | text | default 'Group'. What the group is, such as Cluster or Response, written in the title |
| `title` | text | default 'Sample map'. The chart's title |

Events: `open`

Example: `examples/sample-embedding-chart.sutra.yaml`.

### `genomics/sample-table@1`

Samples as a searchable table - study code, cohort, group, stage, age band, outcome, variant count and QC state.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(sample_id, cohort, sex, population, group, stage, age_band, outcome, variants, qc_state) | required. One row per sample |
| `title` | text | default 'Samples'. The panel's title |
| `sort-by` | text | default 'sample'. The order, one of sample (by study code) or variants (most variants first) |
| `top` | integer | default 200. The most rows shown |

Events: `open`

Example: `examples/sample-table.sutra.yaml`.

## Clinical research and quality

### `genomics/call-quality-chart@1`

The distribution of one call-quality measure - quality score, read depth or allele fraction - with its threshold marked.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(value) | required. One row per call or variant |
| `measure-label` | text | required. What the measure is, such as Read depth |
| `threshold` | number | optional. The value to mark, such as the minimum depth |
| `bins` | integer | default 30. How many bins |
| `fmt` | format | default 'amount2'. How the values are written |
| `title` | text | default ''. The panel's title; the measure's name when not given |

Example: `examples/call-quality-chart.sutra.yaml`.

### `genomics/callset-qc-tiles@1`

A call set's quality as a row of figures - pass rate, Ti/Tv, depth, call rate - each against its expected range.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(metric, value, low, high, unit) | required. One row per quality metric |
| `title` | text | default 'Call-set quality'. The heading over the tiles |
| `as-of` | text | optional. The date of the run, as you want it written |
| `pipeline` | text | optional. The pipeline or release the figures come from, shown under the tiles |

Example: `examples/callset-qc-tiles.sutra.yaml`.

### `genomics/coverage-table@1`

Sequencing coverage per gene or region - mean depth and the share of bases at or above a depth, weakest first.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(region, mean_depth, covered_share, length) | required. One row per gene or region |
| `depth-label` | text | default '20x'. The target depth the share is measured at, such as 20x |
| `min-share` | number | default 0.95. The share below which a region is marked |
| `title` | text | default 'Sequencing coverage'. The panel's title |
| `top` | integer | default 50. The most regions shown |

Example: `examples/coverage-table.sutra.yaml`.

### `genomics/research-use-note@1`

The foot of every genomics page, saying the page is for research display only and where the data comes from.

| Parameter | Kind | Notes |
|---|---|---|
| `source` | text | required. Where the data comes from: a study, a call set, a public database |
| `reference-build` | text | default 'GRCh38'. The reference genome build the positions use |
| `retrieved` | text | optional. The day the data was retrieved, as you want it written |
| `release` | text | optional. The release or version of the source |
| `licence` | text | optional. The licence the data is published under |
| `synthetic` | boolean | default False. True when the data is invented: the line then says no real person is shown |

Example: `examples/research-use-note.sutra.yaml`.

### `genomics/sample-qc-table@1`

Per-sample quality - call rate, depth, het ratio, contamination, sex check - with a state and the failing metric named.

| Parameter | Kind | Notes |
|---|---|---|
| `rows` | table(sample_id, call_rate, mean_depth, het_ratio, contamination, sex_check, state) | required. One row per sample |
| `title` | text | default 'Sample quality'. The panel's title |
| `call-rate-floor` | number | default 0.95. The lowest call rate that passes |
| `depth-floor` | number | default 20. The lowest mean depth that passes |
| `contamination-ceiling` | number | default 0.03. The highest contamination estimate that passes |
| `top` | integer | default 200. The most rows shown |

Events: `open`

Example: `examples/sample-qc-table.sutra.yaml`.

