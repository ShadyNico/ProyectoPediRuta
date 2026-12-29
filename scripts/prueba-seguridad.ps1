# PediRuta - Prueba de seguridad, errores y logs contra el backend REAL (Sprint 4)
#
# Comprueba, con peticiones de verdad, que cada rol solo puede hacer lo suyo, que los
# errores llegan en JSON con codigo de traza, que el login se bloquea tras 5 intentos,
# que el WebSocket exige token y reparte los mensajes segun el rol, y que todo queda en
# los logs de auditoria.
#
# Uso (con Docker y el backend encendidos):
#   powershell -ExecutionPolicy Bypass -File .\scripts\prueba-seguridad.ps1
# Devuelve 0 si todo salio bien; si no, el numero de comprobaciones que fallaron.

param(
    [string]$Api = 'http://localhost:8080',
    [string]$ApiDespacho = 'http://localhost:8081',
    [string]$Salida = ''
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$http = New-Object System.Net.Http.HttpClient
$http.Timeout = [TimeSpan]::FromSeconds(20)
$script:aprobadas = 0
$script:fallidas = 0
$script:lineas = New-Object System.Collections.Generic.List[string]

function Anotar([string]$texto, [string]$color = 'Gray') {
    Write-Host $texto -ForegroundColor $color
    $script:lineas.Add($texto)
}

function Comprobar([string]$nombre, [bool]$ok, [string]$detalle = '') {
    if ($ok) {
        $script:aprobadas++
        Anotar "[OK]    $nombre" 'Green'
    } else {
        $script:fallidas++
        Anotar "[FALLA] $nombre  ->  $detalle" 'Red'
    }
}

function Guardar {
    if ($Salida) { [IO.File]::WriteAllLines($Salida, $script:lineas, (New-Object Text.UTF8Encoding($true))) }
}

# Si el script se cae a mitad de camino, deja escrito por que y no lo hace pasar por bueno
trap {
    Anotar "[ERROR] El script se detuvo en la linea $($_.InvocationInfo.ScriptLineNumber): $($_.Exception.Message)" 'Red'
    Guardar
    exit 99
}

# El backend tiene abierto el log: hay que leerlo permitiendo que otro siga escribiendo
function LeerLog([string]$archivo) {
    $flujo = New-Object IO.FileStream($archivo, [IO.FileMode]::Open, [IO.FileAccess]::Read, [IO.FileShare]::ReadWrite)
    $lector = New-Object IO.StreamReader($flujo, [Text.Encoding]::UTF8)
    try { return $lector.ReadToEnd() } finally { $lector.Dispose() }
}

# Hace una peticion y devuelve { Estado, Datos (JSON), Texto, Traza } sin lanzar errores por 4xx/5xx
function Llamar([string]$metodo, [string]$ruta, [string]$token = $null, $cuerpo = $null, [hashtable]$extra = @{}) {
    # Sprint 5: turnos y ofertas viven en el servicio de Despacho
    $base = if ($ruta -match '^/api/(despachos|camiones/[^/]+/(turno|despacho))') { $ApiDespacho } else { $Api }
    $msg = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::new($metodo), "$base$ruta")
    if ($token) {
        $msg.Headers.Authorization = New-Object System.Net.Http.Headers.AuthenticationHeaderValue('Bearer', $token)
    }
    foreach ($k in $extra.Keys) { $msg.Headers.TryAddWithoutValidation($k, [string]$extra[$k]) | Out-Null }
    if ($null -ne $cuerpo) {
        $json = if ($cuerpo -is [string]) { $cuerpo } else { $cuerpo | ConvertTo-Json -Depth 6 -Compress }
        $msg.Content = New-Object System.Net.Http.StringContent($json, [Text.Encoding]::UTF8, 'application/json')
    }
    $r = $http.SendAsync($msg).Result
    $texto = $r.Content.ReadAsStringAsync().Result
    $datos = $null
    if ($texto) { try { $datos = $texto | ConvertFrom-Json } catch { } }
    $valores = $null
    $traza = $null
    if ($r.Headers.TryGetValues('X-Trace-Id', [ref]$valores)) { $traza = @($valores)[0] }
    return [pscustomobject]@{ Estado = [int]$r.StatusCode; Datos = $datos; Texto = $texto; Traza = $traza }
}

function Entrar([string]$usuario, [string]$clave) {
    $r = Llamar 'POST' '/api/auth/login' $null @{ usuario = $usuario; clave = $clave }
    if ($r.Estado -ne 200) { throw "No se pudo entrar como $usuario ($($r.Estado)): $($r.Texto)" }
    return $r.Datos.token
}

function UrlWs([string]$token) {
    $base = $Api -replace '^http', 'ws'
    if ($token) { return "$base/ws/eventos?access_token=$token" }
    return "$base/ws/eventos"
}

function AbrirWs([string]$token, [string]$origen = $null) {
    $ws = New-Object System.Net.WebSockets.ClientWebSocket
    if ($origen) { $ws.Options.SetRequestHeader('Origin', $origen) }
    try { $ws.ConnectAsync([Uri](UrlWs $token), [Threading.CancellationToken]::None).Wait(5000) | Out-Null } catch { }
    return $ws
}

# Un WebSocket solo admite una lectura a la vez: la que quedo esperando se retoma despues
$script:lecturas = @{}

# Lee los mensajes que lleguen durante unos milisegundos y devuelve sus "tipo"
function TiposRecibidos($ws, [int]$ms = 2500) {
    $tipos = New-Object System.Collections.Generic.List[string]
    if ($ws.State -ne 'Open') { return ,$tipos }
    $limite = [DateTime]::Now.AddMilliseconds($ms)
    $clave = $ws.GetHashCode()
    $lectura = $script:lecturas[$clave]
    while ([DateTime]::Now -lt $limite) {
        if (-not $lectura) {
            $buffer = New-Object byte[] 262144
            $segmento = New-Object 'System.ArraySegment[byte]' -ArgumentList (, $buffer)
            $lectura = @{ Buffer = $buffer; Tarea = $ws.ReceiveAsync($segmento, [Threading.CancellationToken]::None) }
        }
        try { $listo = $lectura.Tarea.Wait(200) } catch { break }
        if ($listo) {
            $texto = [Text.Encoding]::UTF8.GetString($lectura.Buffer, 0, $lectura.Tarea.Result.Count)
            try { $tipos.Add(($texto | ConvertFrom-Json).tipo) } catch { }
            $lectura = $null
        }
    }
    $script:lecturas[$clave] = $lectura
    return ,$tipos
}

function EnviarWs($ws, [string]$texto) {
    $bytes = [Text.Encoding]::UTF8.GetBytes($texto)
    $segmento = New-Object 'System.ArraySegment[byte]' -ArgumentList (, $bytes)
    $ws.SendAsync($segmento, [System.Net.WebSockets.WebSocketMessageType]::Text, $true,
            [Threading.CancellationToken]::None).Wait(3000) | Out-Null
}

Anotar "== PediRuta - prueba de seguridad (Sprint 4) - $(Get-Date -Format 'yyyy-MM-dd HH:mm:ss') ==" 'Cyan'

# ---------------------------------------------------------------- 1. Sin sesion
Anotar '-- 1. Sin sesion' 'Cyan'
$r = Llamar 'GET' '/api/salud'
Comprobar 'La salud es publica (200)' ($r.Estado -eq 200) "estado $($r.Estado)"
Comprobar 'Toda respuesta trae X-Trace-Id' ([bool]$r.Traza) 'sin encabezado'

$r = Llamar 'GET' '/api/productos'
Comprobar 'El catalogo sin token responde 401' ($r.Estado -eq 401) "estado $($r.Estado)"
Comprobar 'El 401 viene en JSON con codigo y traza' ($r.Datos.codigo -eq 401 -and [bool]$r.Datos.traza) $r.Texto

$r = Llamar 'GET' '/api/productos' 'esto.no.sirve'
Comprobar 'Un token falso responde 401' ($r.Estado -eq 401) "estado $($r.Estado)"

# ---------------------------------------------------------------- 2. Login
Anotar '-- 2. Login' 'Cyan'
$r = Llamar 'POST' '/api/auth/login' $null @{ usuario = 'bodega'; clave = 'mal' }
Comprobar 'Clave incorrecta responde 401' ($r.Estado -eq 401) "estado $($r.Estado)"
$mensajeClave = $r.Datos.mensaje
$r = Llamar 'POST' '/api/auth/login' $null @{ usuario = 'nadie'; clave = 'mal' }
Comprobar 'Usuario inexistente recibe el MISMO mensaje' ($r.Estado -eq 401 -and $r.Datos.mensaje -eq $mensajeClave) "$($r.Estado) '$($r.Datos.mensaje)' vs '$mensajeClave'"
$r = Llamar 'POST' '/api/auth/login' $null @{ usuario = ''; clave = '' }
Comprobar 'Login vacio responde 400 con detalles' ($r.Estado -eq 400 -and @($r.Datos.detalles).Count -ge 1) "estado $($r.Estado)"

$admin = Entrar 'admin' 'admin123'
$bodega = Entrar 'bodega' 'bodega123'
$tienda = Entrar 'tienda' 'cliente123'
$despensa = Entrar 'despensa' 'cliente123'
$ana = Entrar 'ana' 'chofer123'
Comprobar 'Los 5 usuarios de prueba entran y reciben token' ($admin -and $bodega -and $tienda -and $despensa -and $ana)

$r = Llamar 'GET' '/api/auth/yo' $ana
Comprobar '/api/auth/yo devuelve rol y placa del token' ($r.Datos.rol -eq 'CHOFER' -and $r.Datos.placa -eq 'PBC-5678') $r.Texto

# Token trucado: se cambia CHOFER por ADMIN dentro del token sin volver a firmarlo
$partes = $ana.Split('.')
$relleno = $partes[1].Replace('-', '+').Replace('_', '/')
while ($relleno.Length % 4) { $relleno += '=' }
$payload = [Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($relleno)).Replace('CHOFER', 'ADMIN')
$nuevo = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($payload)).TrimEnd('=').Replace('+', '-').Replace('/', '_')
$r = Llamar 'GET' '/api/metricas/concurrencia' "$($partes[0]).$nuevo.$($partes[2])"
Comprobar 'Un token con el rol cambiado a mano se rechaza (401)' ($r.Estado -eq 401) "estado $($r.Estado)"

# ---------------------------------------------------------------- 3. Permisos por rol
Anotar '-- 3. Permisos por rol' 'Cyan'
foreach ($par in @(@('admin', $admin), @('bodega', $bodega), @('tienda', $tienda), @('ana', $ana))) {
    $r = Llamar 'GET' '/api/productos' $par[1]
    Comprobar "$($par[0]) ve el catalogo" ($r.Estado -eq 200) "estado $($r.Estado)"
}
$productos = (Llamar 'GET' '/api/productos' $admin).Datos
$producto = @($productos | Where-Object { $_.stock -gt 0 })[0]

$r = Llamar 'PUT' "/api/productos/$($producto.id)/stock" $tienda @{ stock = 9999 }
Comprobar 'Un cliente NO puede cambiar el stock (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/pedidos' $ana
Comprobar 'Un chofer NO ve la lista de pedidos (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/metricas/concurrencia' $bodega
Comprobar 'La bodega NO ve las metricas (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/metricas/concurrencia' $admin
Comprobar 'El administrador SI ve las metricas' ($r.Estado -eq 200) "estado $($r.Estado)"

$pedidoNuevo = @{
    cliente   = 'Tienda La Esquina'
    direccion = 'Prueba de seguridad'
    lat       = -0.2532
    lon       = -79.1718
    items     = @(@{ productoId = $producto.id; cantidad = 1 })
}
$r = Llamar 'POST' '/api/pedidos' $bodega $pedidoNuevo
Comprobar 'La bodega NO puede comprar (403)' ($r.Estado -eq 403) "estado $($r.Estado)"

# ---------------------------------------------------------------- 4. Cada tienda ve solo lo suyo (+ WebSocket)
Anotar '-- 4. Pedidos propios y WebSocket' 'Cyan'
$wsSinToken = AbrirWs $null
Comprobar 'WebSocket sin token: conexion rechazada' ($wsSinToken.State -ne 'Open') "estado $($wsSinToken.State)"
$wsSinToken.Dispose()

$origenProbado = $true
try { $wsAjeno = AbrirWs $bodega 'http://pagina-maliciosa.com' } catch { $origenProbado = $false }
if ($origenProbado) {
    Comprobar 'WebSocket desde una pagina ajena (Origin): rechazado' ($wsAjeno.State -ne 'Open') "estado $($wsAjeno.State)"
    $wsAjeno.Dispose()
} else {
    Anotar '[OMITIDA] Origin ajeno: este .NET no permite cambiar el encabezado Origin' 'Yellow'
}

$wsBodega = AbrirWs $bodega
$wsTienda = AbrirWs $tienda
$wsDespensa = AbrirWs $despensa
$wsAna = AbrirWs $ana
Comprobar 'WebSocket con token: bodega, 2 tiendas y chofer conectados' (
    $wsBodega.State -eq 'Open' -and $wsTienda.State -eq 'Open' -and $wsDespensa.State -eq 'Open' -and $wsAna.State -eq 'Open') `
    "$($wsBodega.State) $($wsTienda.State) $($wsDespensa.State) $($wsAna.State)"

$r = Llamar 'POST' '/api/pedidos' $tienda $pedidoNuevo
Comprobar 'La tienda compra (201) y el pedido queda a su nombre' ($r.Estado -eq 201 -and $r.Datos.creadoPor -eq 'tienda') "estado $($r.Estado) $($r.Texto)"
$idPedido = $r.Datos.id

$tiposBodega = TiposRecibidos $wsBodega
$tiposTienda = TiposRecibidos $wsTienda 500
$tiposDespensa = TiposRecibidos $wsDespensa 500
$tiposAna = TiposRecibidos $wsAna 500
Comprobar 'WebSocket: la bodega recibe el pedido nuevo' ($tiposBodega -contains 'pedido') "recibio: $($tiposBodega -join ',')"
Comprobar 'WebSocket: la tienda duena recibe SU pedido' ($tiposTienda -contains 'pedido') "recibio: $($tiposTienda -join ',')"
Comprobar 'WebSocket: la otra tienda solo recibe el aviso "stock", no el pedido' (
    ($tiposDespensa -contains 'stock') -and -not ($tiposDespensa -contains 'pedido')) "recibio: $($tiposDespensa -join ',')"
Comprobar 'WebSocket: el chofer no recibe pedidos ajenos' (-not ($tiposAna -contains 'pedido')) "recibio: $($tiposAna -join ',')"

EnviarWs $wsAna '{"tipo":"posicion","placa":"PBA-1234","lat":-0.25,"lon":-79.17,"velocidad":20}'
$tiposAna = TiposRecibidos $wsAna 1500
Comprobar 'WebSocket: un chofer NO puede mandar la ubicacion de otro camion' ($tiposAna -contains 'error') "recibio: $($tiposAna -join ',')"

foreach ($ws in @($wsBodega, $wsTienda, $wsDespensa, $wsAna)) { $ws.Dispose() }

$r = Llamar 'GET' "/api/pedidos/$idPedido" $despensa
Comprobar 'Otra tienda NO puede ver ese pedido (404, ni sabe que existe)' ($r.Estado -eq 404) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/pedidos' $despensa
Comprobar 'Otra tienda NO lo ve en su lista' (-not (@($r.Datos).id -contains $idPedido)) 'aparece en la lista'
$r = Llamar 'GET' "/api/pedidos/$idPedido" $tienda
Comprobar 'La tienda duena SI ve su pedido' ($r.Estado -eq 200) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/pedidos' $bodega
Comprobar 'La bodega ve todos los pedidos (incluye el nuevo)' (@($r.Datos).id -contains $idPedido) 'no aparece'
$r = Llamar 'PATCH' "/api/pedidos/$idPedido/estado" $tienda @{ estado = 'CANCELADO' }
Comprobar 'La tienda NO puede cambiar el estado (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'PATCH' "/api/pedidos/$idPedido/estado" $bodega @{ estado = 'CANCELADO' }
Comprobar 'La bodega SI lo cancela (y el stock vuelve)' ($r.Estado -eq 200) "estado $($r.Estado)"

# ---------------------------------------------------------------- 5. El chofer solo opera su camion
Anotar '-- 5. Chofer' 'Cyan'
$r = Llamar 'PUT' '/api/camiones/PBA-1234/turno' $ana @{ enTurno = $false }
Comprobar 'Ana NO puede sacar de turno el camion de Juan (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'POST' '/api/despachos/999999/aceptar' $ana @{ placa = 'PBA-1234' }
Comprobar 'Ana NO puede aceptar pedidos a nombre de otro camion (403)' ($r.Estado -eq 403) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/camiones/PBC-5678/despacho' $ana
Comprobar 'Ana SI consulta la oferta de su camion' ($r.Estado -eq 200 -or $r.Estado -eq 204) "estado $($r.Estado)"

# ---------------------------------------------------------------- 6. Errores claros
Anotar '-- 6. Errores' 'Cyan'
$r = Llamar 'GET' '/api/no-existe' $admin
Comprobar 'Ruta inexistente: 404 en JSON (antes era 500)' ($r.Estado -eq 404 -and $r.Datos.codigo -eq 404) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/pedidos?estado=VOLANDO' $bodega
Comprobar 'Estado inventado: 400 en JSON (antes era 500)' ($r.Estado -eq 400) "estado $($r.Estado)"
$r = Llamar 'POST' '/api/pedidos' $tienda '{esto no es json'
Comprobar 'JSON roto: 400' ($r.Estado -eq 400) "estado $($r.Estado)"
$r = Llamar 'GET' '/api/pedidos/999999' $bodega
Comprobar 'Pedido inexistente: 404 con mensaje claro' ($r.Estado -eq 404 -and [bool]$r.Datos.mensaje) "estado $($r.Estado)"
$miTraza = 'prueba-' + [Guid]::NewGuid().ToString('N').Substring(0, 8)
$r = Llamar 'PATCH' "/api/pedidos/1/estado" $tienda @{ estado = 'LISTO' } @{ 'X-Trace-Id' = $miTraza }
Comprobar 'El codigo de traza enviado vuelve en el error' ($r.Traza -eq $miTraza -and $r.Datos.traza -eq $miTraza) "$($r.Traza) / $($r.Datos.traza)"

# ---------------------------------------------------------------- 7. Fuerza bruta
Anotar '-- 7. Bloqueo por intentos fallidos (usuario carlos)' 'Cyan'
for ($i = 1; $i -le 5; $i++) { Llamar 'POST' '/api/auth/login' $null @{ usuario = 'carlos'; clave = "intento$i" } | Out-Null }
$r = Llamar 'POST' '/api/auth/login' $null @{ usuario = 'carlos'; clave = 'chofer123' }
Comprobar 'Tras 5 fallos, ni la clave correcta entra (429)' ($r.Estado -eq 429) "estado $($r.Estado)"
$r = Llamar 'POST' '/api/auth/login' $null @{ usuario = 'luis'; clave = 'chofer123' }
Comprobar 'El bloqueo de carlos no afecta a luis' ($r.Estado -eq 200) "estado $($r.Estado)"

# ---------------------------------------------------------------- 8. Logs
Anotar '-- 8. Logs de auditoria' 'Cyan'
Start-Sleep -Milliseconds 800
$raiz = Split-Path -Parent $PSScriptRoot
$auditoria = @("$raiz\backend\logs\auditoria.log", "$raiz\logs\auditoria.log") | Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $auditoria) {
    Comprobar 'Existe logs/auditoria.log' $false 'no se encontro el archivo'
} else {
    $texto = LeerLog $auditoria
    foreach ($accion in @('LOGIN_OK', 'LOGIN_FALLIDO', 'LOGIN_BLOQUEADO', 'ACCESO_DENEGADO', 'PEDIDO_CREADO', 'PEDIDO_ESTADO')) {
        Comprobar "auditoria.log registra $accion" ($texto.Contains($accion)) 'no aparece'
    }
    Comprobar 'El codigo de traza del error aparece en auditoria.log' ($texto.Contains($miTraza)) "no aparece $miTraza"
    $general = $auditoria -replace 'auditoria\.log$', 'pediruta.log'
    if (Test-Path $general) {
        $textoGeneral = LeerLog $general
        Comprobar 'pediruta.log tiene la peticion con traza y usuario' ($textoGeneral -match "\[$miTraza tienda\]") 'no aparece'
        Comprobar 'Ningun log guarda el token (access_token)' (-not $textoGeneral.Contains('access_token=')) 'el token aparece en el log'
    }
}

Anotar ''
$color = if ($script:fallidas -eq 0) { 'Green' } else { 'Red' }
Anotar "RESULTADO: $($script:aprobadas) correctas, $($script:fallidas) fallidas" $color
Guardar
$http.Dispose()
exit $script:fallidas
