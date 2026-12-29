package com.medilink.eventvolunteer.advanced;

import com.lowagie.text.Document;
import com.lowagie.text.DocumentException;
import com.lowagie.text.Element;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;

@Service
public class EventReports {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final Map<String,String> LABELS = Map.ofEntries(
            Map.entry("DRAFT","Brouillon"),Map.entry("PUBLISHED","Publié"),Map.entry("CANCELLED","Annulé"),
            Map.entry("COMPLETED","Terminé"),Map.entry("PENDING","En attente"),Map.entry("CONFIRMED","Confirmé"),
            Map.entry("ACCEPTED","Accepté"),Map.entry("REJECTED","Refusé"),Map.entry("AWARENESS","Sensibilisation"),
            Map.entry("SCREENING","Dépistage"),Map.entry("BLOOD_DONATION","Don de sang"),Map.entry("CONFERENCE","Conférence"),
            Map.entry("WORKSHOP","Atelier"),Map.entry("OTHER","Autre"));
    private static final Map<String,String> CHART_LABELS = Map.of(
            "types","Événements par type","statuses","Événements par statut",
            "registrations","Inscriptions par mois","applications","Candidatures par mois",
            "applicationStatuses","Candidatures par statut","topEvents","Top 5 des événements",
            "occupancy","Taux de remplissage par événement (%)","cities","Événements par ville");
    private static final Map<String,String> HEADERS = Map.ofEntries(
            Map.entry("id","ID"),Map.entry("title","Titre"),Map.entry("description","Description"),Map.entry("type","Type"),
            Map.entry("city","Ville"),Map.entry("location","Lieu"),Map.entry("startDate","Début"),Map.entry("endDate","Fin"),
            Map.entry("capacity","Capacité"),Map.entry("status","Statut"),Map.entry("occupied","Occupées"),
            Map.entry("availablePlaces","Disponibles"),Map.entry("eventId","Événement ID"),Map.entry("eventTitle","Événement"),
            Map.entry("eventStatus","Statut Événement"),Map.entry("requiredVolunteers","Bénévoles requis"),Map.entry("startTime","Début"),
            Map.entry("endTime","Fin"),Map.entry("userId","Profil ID"),Map.entry("registeredAt","Inscription"),Map.entry("missionId","Mission ID"),
            Map.entry("missionTitle","Mission"),Map.entry("appliedAt","Candidature"),Map.entry("hoursCompleted","Heures"),
            Map.entry("chart","Indicateur"),Map.entry("label","Libellé"),Map.entry("value","Valeur"));
    private final SearchService search;
    private final int limit;
    public EventReports(SearchService search,@Value("${medilink.event.export-limit:2000}") int limit) {
        this.search=search; this.limit=Math.max(1,limit);
    }

    public ResponseEntity<byte[]> export(SearchService.Resource resource,SearchFilter filter,boolean admin,long userId,String format) {
        SearchPage page=search.export(resource,filter,admin,userId,limit);
        String title=switch(resource) {
            case EVENTS -> "Événements"; case MISSIONS -> "Missions";
            case REGISTRATIONS -> "Inscriptions"; case APPLICATIONS -> "Candidatures";
        };
        return render(title, filterSummary(filter), columns(resource),page.content(),format);
    }

    public ResponseEntity<byte[]> detail(long id,String format) {
        SearchFilter filter=new SearchFilter(null,null,null,null,null,null,null,null,null,null,id,null,null,0,1,"id,asc");
        SearchPage page=search.export(SearchService.Resource.EVENTS,filter,true,0,1);
        if(page.totalElements()==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Événement introuvable");
        List<Map<String,Object>> rows=new ArrayList<>();
        Map<String,Object> event=page.content().get(0);
        List<String> detailFields=new ArrayList<>(columns(SearchService.Resource.EVENTS));
        detailFields.add("description");
        for(String key:detailFields) {
            Map<String,Object> entry=new LinkedHashMap<>();
            entry.put("label",HEADERS.getOrDefault(key,key));entry.put("value",event.get(key));rows.add(entry);
        }
        return render("Fiche Événement #"+id,"Événement "+id,List.of("label","value"),rows,format);
    }

    public ResponseEntity<byte[]> statistics(EventAnalytics.Report report,LocalDate from,LocalDate to,String format) {
        List<Map<String,Object>> rows=new ArrayList<>();
        var k=report.kpis();
        for(var entry:Map.of("Événements",k.events(),"Publiés",k.published(),"Inscriptions actives",k.registrations(),
                "Missions disponibles",k.availableMissions(),"Candidatures en attente",k.pendingApplications(),"Remplissage (%)",k.occupancy()).entrySet())
            rows.add(Map.of("chart","KPI","label",entry.getKey(),"value",entry.getValue()));
        report.charts().forEach((chart,points)->points.forEach(point->rows.add(Map.of("chart",CHART_LABELS.getOrDefault(chart,chart),"label",LABELS.getOrDefault(point.label(),point.label()),"value",point.value()))));
        if(rows.size()>limit) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,"Affinez la période du rapport");
        return render("Statistiques","Période : "+Objects.toString(from,"Toutes")+" • "+Objects.toString(to,"Toutes"),
                List.of("chart","label","value"),rows,format);
    }

    private List<String> columns(SearchService.Resource resource) {
        return switch(resource) {
            case EVENTS -> List.of("id","title","type","city","location","startDate","endDate","capacity","occupied","availablePlaces","status");
            case MISSIONS -> List.of("id","title","eventTitle","startTime","endTime","requiredVolunteers","occupied","availablePlaces","eventStatus");
            case REGISTRATIONS -> List.of("id","eventId","eventTitle","userId","registeredAt","status");
            case APPLICATIONS -> List.of("id","missionId","missionTitle","userId","appliedAt","status","hoursCompleted");
        };
    }

    private String filterSummary(SearchFilter f) {
        Map<String,Object> filters=new LinkedHashMap<>();
        filters.put("Recherche",f.keyword());filters.put("Statut",f.status());filters.put("Type",f.type());filters.put("Ville",f.city());
        filters.put("Début",f.startDate());filters.put("Fin",f.endDate());filters.put("Capacité min",f.minCapacity());filters.put("Capacité max",f.maxCapacity());
        filters.put("Disponibilité",f.available());filters.put("Période",f.period());filters.put("Événement",f.eventId());
        filters.put("Mission",f.missionId());filters.put("Profil",f.userId());filters.put("Tri",f.sort());
        return filters.entrySet().stream().filter(e->e.getValue()!=null && !e.getValue().toString().isBlank())
                .map(e->e.getKey()+" : "+display(e.getValue())).reduce((a,b)->a+" | "+b).orElse("Tous les résultats autorisés");
    }

    private ResponseEntity<byte[]> render(String title,String filters,List<String> columns,List<Map<String,Object>> rows,String format) {
        try {
            boolean pdf="pdf".equalsIgnoreCase(format);
            if(!pdf && !"xlsx".equalsIgnoreCase(format)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Format PDF ou XLSX attendu");
            byte[] bytes=pdf?pdf(title,filters,columns,rows):xlsx(title,filters,columns,rows);
            String extension=pdf?"pdf":"xlsx";
            return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"medilink-event."+extension+"\"")
                    .contentType(MediaType.parseMediaType(pdf?"application/pdf":"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        } catch(IOException | DocumentException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,"Génération du rapport impossible",e);
        }
    }

    private byte[] pdf(String title,String filters,List<String> columns,List<Map<String,Object>> rows) throws IOException,DocumentException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Document doc=new Document(PageSize.A4.rotate(),28,28,32,40);
        PdfWriter writer=PdfWriter.getInstance(doc,out);
        var body=FontFactory.getFont(FontFactory.HELVETICA,9);
        var heading=FontFactory.getFont(FontFactory.HELVETICA_BOLD,10,Color.WHITE);
        writer.setPageEvent(new PdfPageEventHelper(){
            @Override public void onEndPage(PdfWriter w,Document d){
                ColumnText.showTextAligned(w.getDirectContent(),Element.ALIGN_CENTER,
                        new Phrase("MediLink • Event & Volunteer   |   Page "+w.getPageNumber(),body),
                        (d.left()+d.right())/2,d.bottom()-18,0);
            }
        });
        doc.open();
        doc.add(new Paragraph("MediLink  |  "+title,FontFactory.getFont(FontFactory.HELVETICA_BOLD,22,new Color(20,82,145))));
        doc.add(new Paragraph("Généré le "+LocalDateTime.now().format(DATE)+"  •  "+rows.size()+" résultats",body));
        doc.add(new Paragraph(filters,body));
        String totals=totals(columns,rows);if(!totals.isEmpty())doc.add(new Paragraph(totals,body));
        PdfPTable table=new PdfPTable(columns.size());table.setWidthPercentage(100);table.setSpacingBefore(14);
        for(String column:columns) {
            PdfPCell cell=new PdfPCell(new Phrase(HEADERS.getOrDefault(column,column),heading));
            cell.setBackgroundColor(new Color(20,82,145));cell.setPadding(6);table.addCell(cell);
        }
        table.setHeaderRows(1);
        for(Map<String,Object> row:rows) for(String column:columns) {
            PdfPCell cell=new PdfPCell(new Phrase(displayCell(column,row.get(column)),body));cell.setPadding(5);table.addCell(cell);
        }
        doc.add(table);doc.close();return out.toByteArray();
    }

    private byte[] xlsx(String title,String filters,List<String> columns,List<Map<String,Object>> rows) throws IOException {
        try(XSSFWorkbook book=new XSSFWorkbook();ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            Sheet info=book.createSheet("Rapport");
            info.createRow(0).createCell(0).setCellValue("MediLink | "+title);
            info.createRow(1).createCell(0).setCellValue("Généré le "+LocalDateTime.now().format(DATE));
            info.createRow(2).createCell(0).setCellValue(filters);
            info.createRow(3).createCell(0).setCellValue(rows.size());
            info.createRow(4).createCell(0).setCellValue(totals(columns,rows));info.setColumnWidth(0,18000);
            Sheet sheet=book.createSheet("Résultats");
            CellStyle header=book.createCellStyle();header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            org.apache.poi.ss.usermodel.Font font=book.createFont();font.setBold(true);font.setColor(IndexedColors.WHITE.getIndex());header.setFont(font);
            CellStyle dateStyle=book.createCellStyle();dateStyle.setDataFormat(book.createDataFormat().getFormat("dd/mm/yyyy hh:mm"));
            Row first=sheet.createRow(0);
            for(int c=0;c<columns.size();c++) {
                Cell cell=first.createCell(c);cell.setCellValue(HEADERS.getOrDefault(columns.get(c),columns.get(c)));cell.setCellStyle(header);
            }
            int index=1;
            for(Map<String,Object> values:rows) {
                Row row=sheet.createRow(index++);
                for(int c=0;c<columns.size();c++) {
                    Cell cell=row.createCell(c);String column=columns.get(c);Object value=values.get(column);
                    if(value instanceof Number number) cell.setCellValue(number.doubleValue());
                    else if(value instanceof LocalDateTime date) {cell.setCellValue(date);cell.setCellStyle(dateStyle);}
                    else cell.setCellValue(displayCell(column,value));
                }
            }
            sheet.createFreezePane(0,1);sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0,index-1,0,columns.size()-1));
            for(int c=0;c<columns.size();c++) {sheet.autoSizeColumn(c);sheet.setColumnWidth(c,Math.min(14000,Math.max(3000,sheet.getColumnWidth(c)+800)));}
            book.write(out);return out.toByteArray();
        }
    }
    private String totals(List<String> columns,List<Map<String,Object>> rows) {
        List<String> totals=new ArrayList<>();
        for(String column:List.of("capacity","requiredVolunteers","occupied","availablePlaces","hoursCompleted")) {
            if(columns.contains(column)) {
                long total=rows.stream().map(row->row.get(column)).filter(Number.class::isInstance)
                        .mapToLong(value->((Number)value).longValue()).sum();
                totals.add(HEADERS.get(column)+" : "+total);
            }
        }
        return String.join(" | ",totals);
    }

    private String displayCell(String column,Object value) {
        if(value==null) return "";
        if(value instanceof LocalDateTime date) return date.format(DATE);
        if(value instanceof Enum<?> || Set.of("status","type","eventStatus").contains(column)) return LABELS.getOrDefault(value.toString(),value.toString());
        return value.toString();
    }
    private String display(Object value) { return displayCell("status",value); }
}
