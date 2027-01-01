package com.diriabas.liteweather.ui

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale

private const val MAP_HTML = """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<link rel="stylesheet" href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css"/>
<link rel="stylesheet" href="https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.css"/>
<style>
html, body { height: 100%; margin: 0; background: #f2f4f7; }
#map { position: absolute; top: 0; left: 0; right: 0; bottom: 0; background: #dde3ea; }
#bar { position: absolute; left: 8px; right: 64px; top: 8px; z-index: 1000;
  background: rgba(255,255,255,0.95); border-radius: 14px; padding: 8px 12px;
  font: 14px sans-serif; color: #0b1b26; }
#label { font-weight: bold; margin-bottom: 2px; }
#note { font-size: 12px; color: #b00020; }
#slider { width: 100%; }
#legend { margin-top: 4px; font-size: 11px; line-height: 1.6; }
.sw { display: inline-block; width: 10px; height: 10px; border-radius: 3px; margin: 0 3px 0 6px; vertical-align: middle; }
</style>
</head>
<body>
<div id="map"></div>
<div id="bar">
  <div id="label">Загрузка карты...</div>
  <div id="note"></div>
  <input id="slider" type="range" min="0" max="3" value="0">
  <div id="legend">
    <span class="sw" style="background:#81d4fa"></span>слабые
    <span class="sw" style="background:#29b6f6"></span>умеренные
    <span class="sw" style="background:#1565c0"></span>сильные
    <span class="sw" style="background:#6a1b9a"></span>оч. сильные
    <span class="sw" style="background:#80deea"></span>снег
    <span class="sw" style="background:#e91e63"></span>гроза
  </div>
</div>
<script>
var label = document.getElementById('label');
var note = document.getElementById('note');
var slider = document.getElementById('slider');
window.onerror = function (m) { label.textContent = 'Ошибка: ' + m; };

function loadScript(urls, ok, fail) {
  if (!urls.length) { fail(); return; }
  var s = document.createElement('script');
  s.src = urls[0];
  s.onload = ok;
  s.onerror = function () { loadScript(urls.slice(1), ok, fail); };
  document.head.appendChild(s);
}

function start() {
  var LAT = __LAT__, LON = __LON__;
  var map = L.map('map').setView([LAT, LON], 8);
  var tileErrors = 0;
  var tiles = L.tileLayer('https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}.png', {
    subdomains: 'abcd', maxZoom: 12,
    attribution: '&copy; OpenStreetMap &copy; CARTO'
  }).addTo(map);
  tiles.on('tileerror', function () {
    tileErrors++;
    if (tileErrors >= 3) note.textContent = 'Основа карты не загружается';
  });
  L.circleMarker([LAT, LON], {radius: 6, color: '#ffffff', weight: 2, fillColor: '#e53935', fillOpacity: 1}).addTo(map);

  var N = 3;
  var STEP_LAT = 0.25;
  var STEP_LON = 0.25 / Math.cos(LAT * Math.PI / 180);
  var pts = [];
  for (var i = -N; i <= N; i++) {
    for (var j = -N; j <= N; j++) {
      pts.push([LAT + i * STEP_LAT, LON + j * STEP_LON]);
    }
  }
  var lats = pts.map(function (p) { return p[0].toFixed(3); }).join(',');
  var lons = pts.map(function (p) { return p[1].toFixed(3); }).join(',');
  var url = 'https://api.open-meteo.com/v1/forecast?latitude=' + lats + '&longitude=' + lons +
    '&hourly=precipitation,weather_code&forecast_hours=4&timezone=auto';

  var layer = L.layerGroup().addTo(map);
  var data = null;

  function colorFor(mm, code) {
    if (mm == null || mm < 0.1) return null;
    if (code >= 95) return '#e91e63';
    var snow = (code >= 71 && code <= 77) || code == 85 || code == 86;
    if (snow) {
      if (mm < 0.5) return '#e0f7fa';
      if (mm < 2) return '#80deea';
      if (mm < 5) return '#26c6da';
      return '#00838f';
    }
    if (mm < 0.5) return '#81d4fa';
    if (mm < 2) return '#29b6f6';
    if (mm < 5) return '#1565c0';
    return '#6a1b9a';
  }

  function draw(k) {
    layer.clearLayers();
    var any = false;
    for (var n = 0; n < data.length; n++) {
      var h = data[n].hourly;
      var c = colorFor(h.precipitation[k], h.weather_code[k]);
      if (c) {
        any = true;
        var lat = pts[n][0], lon = pts[n][1];
        L.rectangle(
          [[lat - STEP_LAT / 2, lon - STEP_LON / 2], [lat + STEP_LAT / 2, lon + STEP_LON / 2]],
          {stroke: false, fillColor: c, fillOpacity: 0.55}
        ).addTo(layer);
      }
    }
    var t = data[0].hourly.time[k].substring(11, 16);
    label.textContent = 'Прогноз на ' + t + (k == 0 ? ' (сейчас)' : ' (+' + k + ' ч)') +
      (any ? '' : ' · осадков не ожидается');
  }

  label.textContent = 'Загрузка прогноза...';
  fetch(url)
    .then(function (r) { return r.json(); })
    .then(function (d) {
      data = Array.isArray(d) ? d : [d];
      slider.max = data[0].hourly.time.length - 1;
      draw(0);
    })
    .catch(function () { label.textContent = 'Не удалось загрузить прогноз'; });

  slider.addEventListener('input', function () {
    if (data) draw(parseInt(slider.value, 10));
  });
}

loadScript(
  ['https://unpkg.com/leaflet@1.9.4/dist/leaflet.js',
   'https://cdnjs.cloudflare.com/ajax/libs/leaflet/1.9.4/leaflet.js'],
  start,
  function () { label.textContent = 'Не загрузилась библиотека карты (нет интернета?)'; }
);
</script>
</body>
</html>
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PrecipMapScreen(latitude: Double, longitude: Double, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF2F4F7)).systemBarsPadding()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    webViewClient = WebViewClient()
                    val html = MAP_HTML
                        .replace("__LAT__", String.format(Locale.US, "%.4f", latitude))
                        .replace("__LON__", String.format(Locale.US, "%.4f", longitude))
                    loadDataWithBaseURL(
                        "https://github.com/diriabas/LiteWeather",
                        html,
                        "text/html",
                        "utf-8",
                        null,
                    )
                }
            },
        )
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(44.dp)
                .background(Color.White.copy(alpha = 0.95f), CircleShape),
        ) {
            Text("✕", color = Color.Black)
        }
    }
}
