# PediRuta - Prueba de los servicios distribuidos (Sprint 5)
#
# Hace un pedido de verdad que cruza los tres servicios y despues provoca fallos:
# apaga RabbitMQ, Notificaciones y Pedidos, uno por uno, y comprueba que no se pierde nada.
# La lanza probar.cmd. Devuelve 0 si todo salio bien.

param([string]$Salida = '')

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$raiz = Split-Path -Parent $PSScriptRoot
$PEDIDOS = 'http://localhost:8080'
$DESPACHO = 'http://localhost:8081'
$AVISOS = 'http://localhost:8082'
$http = New-Object System.Net.Http.HttpClient
$http.Timeout = [TimeSpan]::FromSeconds(20)
$script:aprobadas = 0
$script:fallidas = 0
$script:lineas = New-Object System.Collections.Generic.List[string]

function Anotar([string]$texto, [string]$color = 'Gray') {
    Write-Host $texto -ForegroundColor $color
    $script:lineas.Add($texto)
    if ($Salida) { [IO.File]::WriteAllLines($Salida, $script:lineas, (New-Object Text.UTF8Encoding($true))) }
}

function Comprobar([string]$nombre, [bool]$ok, [string]$detalle = '') {
    if ($ok) { $script:aprobadas++; Anotar "[OK]    $nombre" 'Green' }
    else { $script:fallidas++; Anotar "[FALLA] $nombre  ->  $detalle" 'Red' }
}

trap {
    Anotar "[ERROR] El script se detuvo en la linea $($_.InvocationInfo.ScriptLineNumber): $($_.Exception.Message)" 'Red'
    cmd /c 'docker start pediruta-rabbit 2>&1' | Out-Null
    exit 99
}

function Llamar([string]$metodo, [string]$url, [string]$token = $null, $cuerpo = $null, [string]$traza = $null) {
    $msg = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::new($metodo), $url)
    if ($token) { $msg.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue('Bearer', $token) }
    if ($traza) { $msg.Headers.TryAddWithoutValidation('X-Trace-Id', $traza) | Out-Null }
    if ($null -ne $cuerpo) {
        $msg.Content = New-Object System.Net.Http.StringContent(($cuerpo | ConvertTo-Json -Depth 6 -Compress), [Text.Encoding]::UTF8, 'application/json')
    }
    try { $r = $http.SendAsync($msg).GetAwaiter().GetResult() } catch { return [pscustomobject]@{ Estado = 0; Datos = $null; Texto = 'sin respuesta' } }
    $texto = $r.Content.ReadAsStringAsync().Result
    $datos = $null
    if ($texto) { try { $datos = $texto | ConvertFrom-Json } catch { } }
    return [pscustomobject]@{ Estado = [int]$r.StatusCode; Datos = $datos; Texto = $texto }
}

function Entrar([string]$usuario, [string]$clave) {
    $r = Llamar 'POST' "$PEDIDOS/api/auth/login" $null @{ usuario = $usuario; clave = $clave }
    if ($r.Estado -ne 200) { throw "No se pudo entrar como $usuario ($($r.Estado))" }
    return $r.Datos.token
}

# Repite hasta que la condicion devuelva algo, o se acabe el tiempo
function Esperar([scriptblock]$condicion, [int]$segundos) {
    $limite = [DateTime]::Now.AddSeconds($segundos)
    do {
        $valor = & $condicion
        if ($valor) { return $valor }
        Start-Sleep -Milliseconds 700
    } while ([DateTime]::Now -lt $limite)
    return $null
}

function Vivo([string]$base) { return (Llamar 'GET' "$base/actuator/health").Estado -ne 0 }

function LeerLog([string]$archivo) {
    if (-not (Test-Path $archivo)) { return '' }
    $flujo = New-Object IO.FileStream($archivo, [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::ReadWrite)
    $lector = New-Object IO.StreamReader($flujo, [Text.Encoding]::UTF8)
    try { return $lector.ReadToEnd() } finally { $lector.Dispose() }
}

function Apagar([int]$puerto) {
    Get-NetTCPConnection -LocalPort $puerto -State Listen -ErrorAction SilentlyContinue |
        Select-Object -ExpandProperty OwningProcess -Unique | ForEach-Object { Stop-Process -Id $_ -Force }
    Start-Sleep -Seconds 1
}

function Encender([string]$carpeta) {
    $mvn = if ($env:MVN) { $env:MVN } else { 'mvn' }
    $log = "$raiz\pruebas-resultados\6-$carpeta-reinicio.txt"
    Start-Process -FilePath 'cmd.exe' -WindowStyle Minimized -WorkingDirectory "$raiz\$carpeta" `
        -ArgumentList "/c `"`"$mvn`" -q -DskipTests spring-boot:run > `"$log`" 2>&1`""
}

function Comprar([string]$traza) {
    $r = Llamar 'POST' "$PEDIDOS/api/pedidos" $tienda @{
        cliente = 'Tienda La Esquina'; direccion = 'Prueba de servicios'; lat = -0.2532; lon = -79.1718
        items = @(@{ productoId = $producto.id; cantidad = 1 })
    } $traza
    if ($r.Estado -ne 201) { throw "La compra respondio $($r.Estado): $($r.Texto)" }
    return $r.Datos.id
}

function Preparar($id, [string]$traza) {
    foreach ($estado in 'PREPARANDO', 'LISTO') {
        $r = Llamar 'PATCH' "$PEDIDOS/api/pedidos/$id/estado" $bodega @{ estado = $estado } $traza
        if ($r.Estado -ne 200) { throw "Pasar a $estado respondio $($r.Estado): $($r.Texto)" }
    }
}

function OfertaDe($id) {
    return @((Llamar 'GET' "$DESPACHO/api/despachos" $admin).Datos) | Where-Object { $_.pedidoId -eq $id -and $_.estado -eq 'OFRECIDO' } | Select-Object -First 1
}

function EstadoDe($id) { return (Llamar 'GET' "$PEDIDOS/api/pedidos/$id" $bodega).Datos.estado }

function Aviso([string]$token, $id, [string]$palabra) {
    return @((Llamar 'GET' "$AVISOS/api/notificaciones" $token).Datos.avisos) | Where-Object { $_.pedidoId -eq $id -and $_.titulo -like "*$palabra*" }
}

Anotar "== PediRuta - prueba de servicios (Sprint 5) - $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') ==" 'Cyan'
$admin = Entrar 'admin' 'admin123'
$bodega = Entrar 'bodega' 'bodega123'
$tienda = Entrar 'tienda' 'cliente123'
$despensa = Entrar 'despensa' 'cliente123'
$producto = @((Llamar 'GET' "$PEDIDOS/api/productos" $admin).Datos | Where-Object { $_.stock -ge 5 })[0]
if (-not $producto) { throw 'No hay un producto con stock 5 o mas para la prueba' }

# ---------------------------------------------------------------- 1
Anotar '-- 1. Tres servicios, un solo login' 'Cyan'
Comprobar 'Despacho acepta el token que emitio Pedidos' ((Llamar 'GET' "$DESPACHO/api/camiones" $admin).Estado -eq 200)
Comprobar 'Notificaciones tambien' ((Llamar 'GET' "$AVISOS/api/notificaciones" $tienda).Estado -eq 200)
Comprobar 'Sin token no entra a ninguno' ((Llamar 'GET' "$DESPACHO/api/camiones").Estado -eq 401 -and (Llamar 'GET' "$AVISOS/api/notificaciones").Estado -eq 401)
Comprobar 'Ni el administrador puede usar las rutas internas (RPC)' ((Llamar 'GET' "$PEDIDOS/interno/pedidos/para-despacho" $admin).Estado -eq 403)

# ---------------------------------------------------------------- 2
Anotar '-- 2. Un pedido que cruza los tres servicios' 'Cyan'
$traza = 'dist-' + [Guid]::NewGuid().ToString('N').Substring(0, 8)
$id = Comprar $traza
$reloj = [Diagnostics.Stopwatch]::StartNew()
Preparar $id $traza
$oferta = Esperar { OfertaDe $id } 25
Comprobar "Cola: Despacho recibe el pedido #$id y lo ofrece" ([bool]$oferta) 'no aparecio la oferta (hay camiones libres?)'
if ($oferta) {
    Anotar "        tardo $($reloj.ElapsedMilliseconds) ms desde que la bodega empezo; ofrecido a $($oferta.placa)"
    $visto = Esperar { $p = (Llamar 'GET' "$PEDIDOS/api/pedidos/$id" $bodega).Datos; $p.asignacion -eq 'ESPERANDO_CHOFER' } 10
    Comprobar 'Cola de vuelta: la bodega ve a quien se ofrecio' ([bool]$visto)
    $r = Llamar 'GET' "$DESPACHO/api/camiones/$($oferta.placa)/ruta" $admin
    Comprobar 'Ruta: el chofer ve el camino por las calles' ($r.Estado -eq 200 -and $r.Datos.segundos -gt 0 -and @($r.Datos.linea).Count -gt 2) "$($r.Estado)"
    if ($r.Estado -eq 200) { Anotar "        $([math]::Round($r.Datos.metros)) m, $([math]::Round($r.Datos.segundos / 60, 1)) min" }
    $r = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/aceptar" $admin @{ placa = $oferta.placa } $traza
    Comprobar 'El chofer acepta' ($r.Estado -eq 200) "$($r.Estado) $($r.Texto)"
    Comprobar 'RPC: Pedidos ya lo tiene EN_CAMINO en ese instante' ((EstadoDe $id) -eq 'EN_CAMINO') (EstadoDe $id)
    $r = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/aceptar" $admin @{ placa = $oferta.placa }
    Comprobar 'Aceptar dos veces no da error ni cambia nada' ($r.Estado -eq 200) "$($r.Estado)"
    $r = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/entregar" $admin @{ placa = $oferta.placa } $traza
    Comprobar 'El chofer entrega y Pedidos lo registra' ($r.Estado -eq 200 -and (EstadoDe $id) -eq 'ENTREGADO') "$($r.Estado) $(EstadoDe $id)"
    Comprobar 'La tienda recibe el aviso de entregado' ([bool](Esperar { Aviso $tienda $id 'entregado' } 10))
    Comprobar 'La otra tienda no recibe avisos de ese pedido' (-not (Aviso $despensa $id ''))
}
Start-Sleep -Seconds 1
Comprobar 'El mismo codigo de traza esta en el log de los tres servicios' (
    (LeerLog "$raiz\backend\logs\pediruta.log").Contains($traza) -and
    (LeerLog "$raiz\servicio-despacho\logs\despacho.log").Contains($traza) -and
    (LeerLog "$raiz\servicio-notificaciones\logs\notificaciones.log").Contains($traza)) $traza

# ---------------------------------------------------------------- 2b
Anotar '-- 2b. Comparacion de algoritmos de rutas (Sprint 6)' 'Cyan'
$viaje = 'desdeLat=-0.256&desdeLon=-79.168&hastaLat=-0.287&hastaLon=-79.195'
$r = Llamar 'GET' "$DESPACHO/api/rutas/comparar?$viaje" $admin
$a = @($r.Datos.algoritmos)
Comprobar 'Responde con los tres algoritmos' ($r.Estado -eq 200 -and $a.Count -eq 3) "$($r.Estado)"
if ($a.Count -eq 3) {
    Comprobar 'Los tres dan la misma duracion de viaje' ([math]::Abs($a[0].segundos - $a[1].segundos) -lt 0.001 -and [math]::Abs($a[0].segundos - $a[2].segundos) -lt 0.001)
    Comprobar 'El mejorado revisa menos cruces que A* y A* menos que Dijkstra' ($a[2].revisados -lt $a[1].revisados -and $a[1].revisados -lt $a[0].revisados) "$($a[0].revisados) $($a[1].revisados) $($a[2].revisados)"
    foreach ($x in $a) { Anotar "        $($x.algoritmo): $($x.revisados) cruces, $([math]::Round($x.microseg)) us" }
}
Comprobar 'Un punto en Guayaquil se rechaza con 400' ((Llamar 'GET' "$DESPACHO/api/rutas/comparar?desdeLat=-0.256&desdeLon=-79.168&hastaLat=-2.19&hastaLon=-79.88" $admin).Estado -eq 400)
Comprobar 'Solo el administrador compara algoritmos' ((Llamar 'GET' "$DESPACHO/api/rutas/comparar?$viaje" $tienda).Estado -eq 403)

# ---------------------------------------------------------------- 3
Anotar '-- 3. Se apaga RabbitMQ' 'Cyan'
cmd /c 'docker stop pediruta-rabbit 2>&1' | Out-Null
$id = Comprar $null
Comprobar "Sin RabbitMQ la tienda igual puede comprar (#$id)" ([bool]$id)
Preparar $id $null
$oferta = Esperar { OfertaDe $id } 40
Comprobar 'Despacho se entera igual, por la conciliacion' ([bool]$oferta) 'no aparecio la oferta en 40 s'
if ($oferta) {
    $a = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/aceptar" $admin @{ placa = $oferta.placa }
    $e = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/entregar" $admin @{ placa = $oferta.placa }
    Comprobar 'Se acepta y se entrega sin RabbitMQ' ($a.Estado -eq 200 -and $e.Estado -eq 200) "$($a.Estado) $($e.Estado)"
}
Comprobar 'El aviso todavia no llega (esta esperando)' (-not (Aviso $tienda $id 'preparaci'))
cmd /c 'docker start pediruta-rabbit 2>&1' | Out-Null
Comprobar 'Al volver RabbitMQ, los avisos que esperaban llegan' ([bool](Esperar { Aviso $tienda $id 'preparaci' } 90))

# ---------------------------------------------------------------- 4
Anotar '-- 4. Se apaga Notificaciones' 'Cyan'
Apagar 8082
Comprobar 'Notificaciones esta apagado' (-not (Vivo $AVISOS))
$id = Comprar $null
$r = Llamar 'PATCH' "$PEDIDOS/api/pedidos/$id/estado" $bodega @{ estado = 'CANCELADO' }
Comprobar "La tienda compra y la bodega cancela como siempre (#$id)" ($r.Estado -eq 200) "$($r.Estado)"
Encender 'servicio-notificaciones'
Comprobar 'Al encenderlo, recibe el aviso que lo esperaba en la cola' ([bool](Esperar { Aviso $tienda $id 'cancelado' } 90))

# ---------------------------------------------------------------- 5
Anotar '-- 5. Se apaga Pedidos justo cuando el chofer acepta' 'Cyan'
$id = Comprar $null
Preparar $id $null
$oferta = Esperar { OfertaDe $id } 40
Comprobar "Hay una oferta abierta (#$id)" ([bool]$oferta)
if ($oferta) {
    Apagar 8080
    $r = Llamar 'POST' "$DESPACHO/api/despachos/$($oferta.id)/aceptar" $admin @{ placa = $oferta.placa }
    Comprobar 'Aceptar responde 503 con un mensaje claro' ($r.Estado -eq 503 -and [bool]$r.Datos.mensaje) "$($r.Estado) $($r.Texto)"
    $r = Llamar 'GET' "$DESPACHO/api/camiones/$($oferta.placa)/despacho" $admin
    Comprobar 'La oferta sigue abierta: no quedo a medias' ($r.Datos.estado -eq 'OFRECIDO') "$($r.Datos.estado)"
    Encender 'backend'
    Comprobar 'Pedidos vuelve a encender' ([bool](Esperar { Vivo $PEDIDOS } 90))
    $fin = Esperar {
        $o = OfertaDe $id
        if ($o) { (Llamar 'POST' "$DESPACHO/api/despachos/$($o.id)/aceptar" $admin @{ placa = $o.placa }).Estado -eq 200 }
    } 90
    Comprobar 'El pedido se acepta despues, sin perderse' ([bool]$fin -and (EstadoDe $id) -eq 'EN_CAMINO') (EstadoDe $id)
    $d = @((Llamar 'GET' "$DESPACHO/api/despachos" $admin).Datos) | Where-Object { $_.pedidoId -eq $id } | Select-Object -First 1
    if ($d) { Llamar 'POST' "$DESPACHO/api/despachos/$($d.id)/entregar" $admin @{ placa = $d.placa } | Out-Null }
    Comprobar 'Y se entrega' ((EstadoDe $id) -eq 'ENTREGADO') (EstadoDe $id)
}

# ---------------------------------------------------------------- 6
$muertos = cmd /c 'docker exec pediruta-rabbit rabbitmqctl -q list_queues name messages 2>&1' | Out-String
Comprobar 'Ningun mensaje termino en la cola de muertos' ($muertos -match 'pediruta\.muertos\s+0') $muertos

Anotar ''
Anotar "RESULTADO: $($script:aprobadas) correctas, $($script:fallidas) fallidas"
exit $script:fallidas
