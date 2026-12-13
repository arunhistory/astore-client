// A17 は管理Webと管理アプリのWebViewで同じ表示・API組み立てを使用する。
export function countLabel(count) {
  return count == null ? '—' : String(count);
}
export function statsPath(filter, suffix, extra) {
  suffix = suffix || '';
  extra = extra || {};
  var values = { from: filter.from, to: filter.to };
  if (suffix !== '/top' && filter.app_id) values.app_id = filter.app_id;
  Object.keys(extra).forEach(function (key) {
    values[key] = extra[key];
  });
  return (
    '/admin/v1/stats/demographics' +
    suffix +
    '?' +
    Object.keys(values)
      .map(function (key) {
        return encodeURIComponent(key) + '=' + encodeURIComponent(values[key]);
      })
      .join('&')
  );
}
export function topPath(filter, cell) {
  return statsPath(filter, '/top', { age_band: cell.age_band, gender: cell.gender, limit: '20' });
}
export function seriesPath(filter, granularity, selected) {
  var extra = { granularity: granularity };
  if (selected) {
    extra.age_band = selected.age_band;
    extra.gender = selected.gender;
  }
  return statsPath(filter, '/series', extra);
}
