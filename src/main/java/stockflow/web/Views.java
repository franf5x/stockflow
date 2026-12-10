package stockflow.web;
import stockflow.model.User;
import stockflow.service.ReportService.Result;
import java.util.*;
import java.time.LocalDate;
/** Vista MVC: solamente HTML y datos recibidos; no consulta la base de datos. */
public final class Views {
    private Views() {}
    public static String e(Object o){return Objects.toString(o,"").replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;");}
    public static String field(String label,String name,String type,String value){return "<label>"+e(label)+"<input required name='"+e(name)+"' type='"+type+"' value='"+e(value)+"'></label>";}
    public static String form(String action,String sid){return "<form method='post' action='"+action+"'><input type='hidden' name='csrf' value='"+e(sid)+"'>";}
    public static String table(List<Map<String,String>> data){
        if(data.isEmpty())return "<p class='note'>No hay registros para esta consulta.</p>";
        var b=new StringBuilder("<div class='scroll'><table><thead><tr>");for(var key:data.get(0).keySet())b.append("<th>").append(e(key)).append("</th>");b.append("</tr></thead><tbody>");
        for(var row:data){b.append("<tr>");for(var value:row.values())b.append("<td>").append(e(value)).append("</td>");b.append("</tr>");}return b.append("</tbody></table></div>").toString();
    }
    public static String page(String title,String body,User u,String sid){
        String nav=u==null?"<a href='/login'>Ingresar</a><a href='/registro'>Registrar negocio</a>":"<a href='/'>Dashboard</a><a href='/inventario'>Inventario</a><a href='/alertas'>Alertas</a><a href='/reportes'>Reportes</a><a href='/historial'>Historial</a>"+(u.canWrite()?"<a href='/cargas'>Cargar datos</a>":"")+(u.owner()?"<a href='/usuarios'>Usuarios</a><a href='/monitoreo'>Monitoreo</a>":"");
        return "<!doctype html><html lang='es'><head><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>StockFlow · "+e(title)+"</title><style>body{margin:0;background:#f7fafb;color:#18333a;font:16px system-ui}header,main{max-width:1100px;margin:auto;padding:24px}header{background:#d5ecee;border-radius:0 0 14px 14px}nav{display:flex;gap:16px;flex-wrap:wrap;margin-top:18px}a{color:#245964}h1{font-size:28px}h2{font-size:21px;margin-top:28px}form{max-width:720px}label{display:block;margin:14px 0}input,select,textarea,button{font:inherit;padding:10px;border:1px solid #829ea4;border-radius:6px;box-sizing:border-box}input,textarea{display:block;width:100%;margin-top:6px}textarea{height:190px}button{background:#d5e3f0;cursor:pointer;margin:8px 8px 8px 0}table{border-collapse:collapse;width:100%;background:white}td,th{text-align:left;padding:12px;border-bottom:1px solid #d4dedf}th{background:#e8efd8}.scroll{overflow:auto}.note{padding:16px;background:#e9eef0}.error{background:#ffe4df;padding:16px}.cards{display:grid;grid-template-columns:repeat(auto-fit,minmax(160px,1fr));gap:12px;margin:20px 0}.card{padding:18px;background:#d5e8ef;border-radius:10px}.card:nth-child(even){background:#e8efd8}.card strong{display:block;font-size:24px}footer{padding:24px;text-align:center}a:focus,button:focus,input:focus,textarea:focus,select:focus{outline:3px solid #366aad}</style></head><body><header><strong>StockFlow</strong> · Proyecto final · 1.0.0 · "+(u==null?"Demo local":e(u.rol()))+"<nav>"+nav+"</nav></header><main><h1>"+e(title)+"</h1>"+body+"</main><footer>Proyecto final · 1.0.0 · Datos locales · PEN · Inventario por unidades"+(u==null?"":form("/salir",sid)+"<button>Cerrar sesión</button></form>")+"</footer></body></html>";
    }
    public static String login(){return form("/login","")+field("Correo","correo","email","")+field("Contraseña","clave","password","")+"<button>Ingresar</button></form>";}
    public static String register(){return form("/registro","")+field("Negocio","nombre","text","")+field("Identificación","identificacion","text","")+field("Dirección","direccion","text","")+field("Contacto","contacto","text","")+field("Correo del propietario","correo","email","")+field("Contraseña (8 a 128 caracteres)","clave","password","")+"<p>Moneda PEN · Unidad: unidad</p><button>Crear negocio</button></form>";}
    public static String load(String sid){return "<p>Primero cargue productos y después ventas. CSV UTF-8, coma, punto decimal, fechas YYYY-MM-DD. Máximo 10 000 registros y 8 MB por solicitud.</p><p>El stock es una fotografía actual: las ventas históricas no vuelven a descontarlo.</p>"+form("/cargas",sid)+"<label>Tipo<select name='tipo'><option value='productos'>Productos e inventario</option><option value='ventas'>Ventas</option></select></label><label>Archivo CSV<input type='file' accept='.csv' id='archivo'></label><input type='hidden' name='archivo' id='nombre' value='contenido-manual.csv'><label>Contenido CSV<textarea name='csv' id='csv' required></textarea></label><button>Validar y procesar</button></form><h2>Columnas exactas</h2><p>Productos: codigo,nombre,categoria,costo,stock,minimo</p><p>Ventas: venta,fecha,producto,cantidad,precio</p><script>document.getElementById('archivo').onchange=async function(){if(this.files[0]){document.getElementById('csv').value=await this.files[0].text();document.getElementById('nombre').value=this.files[0].name;}};</script>";}
    public static String inventory(List<Map<String,String>> rows,User u,String sid){return inventory(rows,u,sid,"codigo");}
    /** GET orden accepts codigo, nombre, categoria, stock, costo, minimo and optional _desc. */
    public static String inventory(List<Map<String,String>> rows,User u,String sid,String order){
        var fields=List.of("codigo","nombre","categoria","stock","costo","minimo");
        String selected=order==null?"codigo":order;
        boolean descending=selected.endsWith("_desc");
        String field=descending?selected.substring(0,selected.length()-5):selected;
        if(!fields.contains(field)){field="codigo";selected="codigo";descending=false;}
        String key=field.toUpperCase(Locale.ROOT);
        Comparator<Map<String,String>> comparator=List.of("stock","costo","minimo").contains(field)
            ?Comparator.comparing(row->new java.math.BigDecimal(row.getOrDefault(key,"0")))
            :Comparator.comparing(row->row.getOrDefault(key,""),String.CASE_INSENSITIVE_ORDER);
        if(descending)comparator=comparator.reversed();
        var sorted=new ArrayList<>(rows);
        sorted.sort(comparator.thenComparing(row->row.getOrDefault("CODIGO","")));
        var controls=new StringBuilder("<form method='get' action='/inventario'><label>Ordenar inventario<select name='orden'>");
        for(String f:fields)for(String suffix:List.of("","_desc")){
            String option=f+suffix;
            controls.append("<option value='").append(option).append("'").append(option.equals(selected)?" selected":"").append(">").append(e(f)).append(suffix.isEmpty()?" (ascendente)":" (descendente)").append("</option>");
        }
        controls.append("</select></label><button>Ordenar</button></form>");
        return controls+table(sorted)+(u.canWrite()?"<h2>Configurar stock mínimo</h2>"+form("/inventario",sid)+field("Código","codigo","text","")+field("Stock mínimo","minimo","number","5")+"<button>Guardar mínimo</button></form>":"");
    }
    private static String roles(){return "<label>Rol<select name='rol'><option>ENCARGADO</option><option>ASESOR</option></select></label>";}
    public static String users(List<Map<String,String>> rows,String sid){return table(rows)+"<h2>Crear usuario</h2>"+form("/usuarios",sid)+field("Correo","correo","email","")+field("Contraseña","clave","password","")+roles()+"<button>Crear usuario</button></form><h2>Cambiar rol y estado</h2><p>La cuenta del propietario está protegida.</p>"+form("/usuarios",sid)+field("ID del usuario","id","number","")+roles()+"<label>Estado<select name='activo'><option value='true'>Activo</option><option value='false'>Inactivo</option></select></label><button>Actualizar usuario</button></form>";}
    public static String report(Result r,Map<String,String> m){
        String filters="<form method='get'>"+field("Desde","desde","date",r.from().toString())+field("Hasta","hasta","date",r.to().toString())+"<label>Categoría (vacío: todas)<input name='categoria' value='"+e(m.getOrDefault("categoria",""))+"'></label><label>Código de producto (vacío: todos)<input name='producto' value='"+e(m.getOrDefault("producto",""))+"'></label><button>Aplicar filtros</button><button name='exportar' value='csv'>Exportar CSV</button><button name='exportar' value='xlsx'>Exportar Excel</button></form>";
        return "<div class='cards'>"+card("Ventas S/",r.sales())+card("Unidades",r.units())+card("Transacciones",r.transactions())+card("Inventario actual S/",r.value())+card("Productos críticos",r.critical())+card("Sin ventas",r.idle())+"</div>"+filters+"<p>Productos ordenados por unidades vendidas. El indicador UNIDADES_VENDIDAS / STOCK_ACTUAL divide las unidades del período entre el stock de la última carga (fotografía actual); no es una rotación real ni financiera. Sin inventario promedio del período no se puede calcular una rotación genuina. Con stock cero se muestra N/D. El inventario no corresponde a la fecha del filtro.</p>"+salesChart(r)+table(r.rows());
    }
    /** Inline SVG plus an accessible table of exact daily values. */
    private static String salesChart(Result r){
        String heading="<h2>Historial diario de ventas</h2><p>Ventas en PEN con los mismos filtros del reporte. Solo se muestran días con ventas registradas; los días omitidos no tienen ventas registradas.</p>";
        if(r.dailySales().isEmpty())return heading+"<p class='note'>Sin historial diario disponible para esta consulta.</p>";
        var max=r.dailySales().stream().map(row->new java.math.BigDecimal(row.get("VENTAS"))).max(java.math.BigDecimal::compareTo).orElse(java.math.BigDecimal.ZERO);
        long span=Math.max(1,java.time.temporal.ChronoUnit.DAYS.between(r.from(),r.to()));
        var svg=new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 800 280' role='img' aria-labelledby='sales-history-title' style='width:100%;max-width:900px'><title id='sales-history-title'>Ventas diarias en PEN</title><line x1='60' y1='220' x2='740' y2='220' stroke='#829ea4'/>");
        svg.append("<text x='60' y='20'>Máximo: ").append(e(max.toPlainString())).append(" PEN</text>");
        for(var day:r.dailySales()){
            LocalDate date=LocalDate.parse(day.get("FECHA"));
            long offset=java.time.temporal.ChronoUnit.DAYS.between(r.from(),date);
            double x=70+660.0*offset/span;
            double height=max.signum()==0?0:new java.math.BigDecimal(day.get("VENTAS")).divide(max,8,java.math.RoundingMode.HALF_UP).doubleValue()*160;
            String label=day.get("FECHA")+": "+day.get("VENTAS")+" PEN";
            svg.append("<rect x='").append(x-2).append("' y='").append(220-height).append("' width='4' height='").append(height).append("' fill='#245964'><title>").append(e(label)).append("</title></rect>");
        }
        svg.append("<text x='60' y='250'>").append(e(r.from())).append("</text><text x='740' y='250' text-anchor='end'>").append(e(r.to())).append("</text></svg>");
        return heading+svg+"<details><summary>Ver valores diarios exactos</summary>"+table(r.dailySales())+"</details>";
    }
    private static String card(String label,Object value){return "<div class='card'>"+e(label)+"<strong>"+e(value)+"</strong></div>";}
}
