# Functions (level 1.13)

## logic

if(cond, then, else?); ifs(...pairs); switch(x, ...cases); iferror(x, fallback); is_error(x); let(...bindings); choose(i, ...values); coalesce(...values); nonblank(...values); within(v, range); one_of(v, choices); has(list, v); any_of(list, values); all_of(list, values); link(id, kind?, label?); type_of(x); is_number(x); is_text(x); is_date(x); is_boolean(x); is_blank(x)

## math

abs(x); sign(x); sqrt(x); exp(x); ln(x); log10(x); log(x, base?); round(x, n?); round_up(x, n?); round_down(x, n?); round_sig(x, digits); mround(x, m); ceiling(x, m?); floor(x, m?); mod(x, y); power(x, y); clamp(x, lo, hi); fact(n); combin(n, k); permut(n, k); gcd(...values); lcm(...values); even(x); odd(x); pi(); sin(x); cos(x); tan(x); asin(x); acos(x); atan(x); sinh(x); cosh(x); tanh(x); radians(x); degrees(x); atan2(x, y); base(n, radix, min_len?); decimal(text, radix); least(...values); greatest(...values); min(...values); max(...values)

## text

upper(s); lower(s); proper(s); trim(s); clean(s); len(s); char(n); code(s); reverse(s); left(s, n); right(s, n); mid(s, start, n); rept(s, n); exact(a, b); split(s, sep); contains(where, part); starts_with(s, prefix); ends_with(s, suffix); matches(s, re); matches_case(s, re); fmt(v, format); text(v, format); replace(s, old, new); regex_replace(s, re, by); regex_extract(s, re, group?); find(part, s, start?); search(part, s, start?); text_before(s, delimiter, instance?); text_after(s, delimiter, instance?); value(text, decimal_sep?, group_sep?); pad(s, n, char?, side?); plural(n, one, other?); string(v); join(list, sep?); concat(...parts)

## dates

asof(); date(text, month?, day?); timestamp(text); year(d); quarter(d); month(d); week(d); day(d); hour(t); minute(t); second(t); weekday(d, type?); days_between(a, b); edate(d, n); eomonth(d, n?); days360(a, b, european?); datedif(a, b, unit); yearfrac(a, b, basis); intck(interval, a, b, calendar?); is_business_day(d, calendar?); business_days_between(a, b, calendar?); shift_date(d, n, unit?, calendar?)

## lists

size(x); first(list); last(list); flatten(list); unique(list); take(list, n); drop(list, n); sequence(n, start?, step?); map(list, expr); reduce(list, init, expr); sort(list, ...keys); group(list, key, aggregate?, by?); fillmissing(list, method, value?); interp1(xs, ys, xq, method?); polyval(p, x); trapz(a, b?); cumtrapz(a, b?); union(a, b); intersect(a, b); difference(a, b); is_member(x, list)

## aggregates

sum(list, field?); count(list?, field?); avg(list, field?); median(list, field?); variance(list, field?); stddev(list, field?); variance_pop(list, field?); stddev_pop(list, field?); distinct(list, field?); string_agg(list, field?, sep, distinct?); percentile(list, field?, p); wavg(a, b, c?); span(list, field?)

## statistics

norm_dist(x, mean, sd, cumulative?); norm_inv(p, mean, sd); norm_s_dist(z, cumulative?); norm_s_inv(p); lognorm_dist(x, mean, sd, cumulative?); lognorm_inv(p, mean, sd); t_dist(x, df, cumulative?); t_inv(p, df); chisq_dist(x, df, cumulative?); chisq_inv(p, df); f_dist(x, df1, df2, cumulative?); f_inv(p, df1, df2); binom_dist(k, n, p, cumulative?); binom_inv(n, p, alpha); poisson_dist(k, mean, cumulative?); expon_dist(x, lambda, cumulative?); gamma_dist(x, alpha, beta, cumulative?); gamma_inv(p, alpha, beta); gamma(x); gamma_ln(x); beta_dist(x, alpha, beta, cumulative?, lo?, hi?); beta_inv(p, alpha, beta, lo?, hi?); weibull_dist(x, alpha, beta, cumulative?); hypgeom_dist(k, n, big_k, big_n, cumulative?); negbinom_dist(failures, successes, p, cumulative?); erf(x); erfc(x); standardize(x, mean, sd); confidence_norm(alpha, sd, n); confidence_t(alpha, sd, n); fisher(x); fisher_inv(y)

## finance

npv(rate, flows); xnpv(rate, flows, dates); irr(flows, guess?); xirr(flows, dates, guess?); mirr(flows, finance_rate, reinvest_rate); pv(rate, nper, pmt, fv?, type?); fv(rate, nper, pmt, pv?, type?); pmt(rate, nper, pv, fv?, type?); nper(rate, pmt, pv, fv?, type?); ipmt(rate, per, nper, pv, fv?, type?); ppmt(rate, per, nper, pv, fv?, type?); rate(nper, pmt, pv, fv?, type?, guess?); cumipmt(rate, nper, pv, start, end, type); cumprinc(rate, nper, pv, start, end, type); effect(nominal_rate, periods); nominal(effect_rate, periods); fvschedule(principal, rates); rri(nper, pv, fv); pduration(rate, pv, fv); accrued(rate, from, to, basis?, par?); dollarde(price, fraction); dollarfr(price, fraction); macaulay_duration(flows, when, yield, frequency?, settle?); modified_duration(flows, when, yield, frequency?, settle?); convexity(flows, when, yield, frequency?, settle?)

## other

days; matchesCase; oneOf; startsWith; today
