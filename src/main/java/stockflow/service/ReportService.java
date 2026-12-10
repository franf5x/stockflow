package stockflow.service;
import stockflow.dao.ReportDao;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
/** Agrega indicadores sin depender de H2 ni de la interfaz HTTP. */
public final class ReportService {
    public record Result(LocalDate from,LocalDate to,List<Map<String,String>> rows,BigDecimal sales,long units,long transactions,BigDecimal value,long critical,long idle,List<Map<String,String>> dailySales) {
        public Result(LocalDate from,LocalDate to,List<Map<String,String>> rows,BigDecimal sales,long units,long transactions,BigDecimal value,long critical,long idle){this(from,to,rows,sales,units,transactions,value,critical,idle,List.of());}
    }
    private final ReportDao dao;
    public ReportService(ReportDao dao){this.dao=dao;}
    public Result query(long business,Map<String,String> filters)throws Exception {
        LocalDate from,to;
        try{from=LocalDate.parse(filters.getOrDefault("desde","2026-01-01"));to=LocalDate.parse(filters.getOrDefault("hasta",LocalDate.now().toString()));}
        catch(java.time.format.DateTimeParseException ex){throw new IllegalArgumentException("Fecha inválida: use YYYY-MM-DD.");}
        if(from.isAfter(to))throw new IllegalArgumentException("La fecha inicial debe ser anterior o igual a la final.");
        String category=filters.getOrDefault("categoria",""),product=filters.getOrDefault("producto","");
        var data=new ArrayList<Map<String,String>>();
        for(var row:dao.report(business,from,to,category,product))data.add(new LinkedHashMap<>(row));
        BigDecimal sales=BigDecimal.ZERO,value=BigDecimal.ZERO;long units=0,critical=0,idle=0;
        for(var row:data){sales=sales.add(new BigDecimal(row.get("VENTAS")));value=value.add(new BigDecimal(row.get("VALOR_INVENTARIO")));long q=Long.parseLong(row.get("UNIDADES"));units+=q;if(q==0)idle++;boolean low=StockPolicy.critical(Integer.parseInt(row.get("STOCK")),Integer.parseInt(row.get("MINIMO")));if(low)critical++;row.put("ALERTA",low?"REVISAR REPOSICION":"NORMAL");}
        for(var row:data){
            long stock=Long.parseLong(row.get("STOCK"));
            row.put("UNIDADES_VENDIDAS / STOCK_ACTUAL",stock==0?"N/D (stock cero)":new BigDecimal(row.get("UNIDADES")).divide(BigDecimal.valueOf(stock),2,java.math.RoundingMode.HALF_UP).toPlainString());
        }
        return new Result(from,to,data,sales,units,dao.transactions(business,from,to,category,product),value,critical,idle,dao.dailySales(business,from,to,category,product));
    }
}
