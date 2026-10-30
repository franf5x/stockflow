package stockflow.service;
import stockflow.dao.ReportDao;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
/** Agrega indicadores sin depender de H2 ni de la interfaz HTTP. */
public final class ReportService {
    public record Result(LocalDate from,LocalDate to,List<Map<String,String>> rows,BigDecimal sales,long units,long transactions,BigDecimal value,long critical,long idle) {}
    private final ReportDao dao;
    public ReportService(ReportDao dao){this.dao=dao;}
    public Result query(long business,Map<String,String> filters)throws Exception {
        var from=LocalDate.parse(filters.getOrDefault("desde","2026-01-01"));var to=LocalDate.parse(filters.getOrDefault("hasta",LocalDate.now().toString()));
        if(from.isAfter(to))throw new IllegalArgumentException("La fecha inicial debe ser anterior o igual a la final.");
        String category=filters.getOrDefault("categoria",""),product=filters.getOrDefault("producto","");
        var data=dao.report(business,from,to,category,product);
        BigDecimal sales=BigDecimal.ZERO,value=BigDecimal.ZERO;long units=0,critical=0,idle=0;
        for(var row:data){sales=sales.add(new BigDecimal(row.get("VENTAS")));value=value.add(new BigDecimal(row.get("VALOR_INVENTARIO")));long q=Long.parseLong(row.get("UNIDADES"));units+=q;if(q==0)idle++;boolean low=StockPolicy.critical(Integer.parseInt(row.get("STOCK")),Integer.parseInt(row.get("MINIMO")));if(low)critical++;row.put("ALERTA",low?"REVISAR REPOSICION":"NORMAL");}
        return new Result(from,to,data,sales,units,dao.transactions(business,from,to,category,product),value,critical,idle);
    }
}
