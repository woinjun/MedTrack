package com.medtrack.data

import android.util.Xml
import java.io.*
import java.util.zip.*
import org.xmlpull.v1.XmlPullParser as Parser

typealias Grid=List<List<String>>

object Sheet {
    private const val MAX=8*1024*1024
    private fun checkRow(row:List<String>,n:Int) {
        require(n<=5001 && row.size<=64 && row.all {it.length<=32767}) {"上限 5000 行数据、64 列、单格 32767 字符"}
    }
    fun read(input:InputStream):Grid {
        val data=input.limited(MAX)
        val grid=if(data.take(2)==listOf(80.toByte(),75.toByte())) xlsx(data) else
            parse(data.decodeToString(throwOnInvalidSequence=true).removePrefix("\uFEFF"))
        require(grid.isNotEmpty() && grid.first().all {it.isNotBlank()} && grid.first().distinct().size==grid.first().size) {"第一行需填写不重复的列名"}
        require(grid.none {it.size>grid.first().size}) {"存在超出标题列的数据"}
        return grid
    }
    private fun parse(text:String):Grid {
        val rows=mutableListOf<List<String>>()
        var row=mutableListOf<String>()
        val field=StringBuilder()
        var quote=false
        var ended=false
        fun cell() {row.add(field.toString());field.clear();ended=false;require(row.size<=64)}
        fun line() {
            cell()
            if(row.any {it.isNotBlank()}) {checkRow(row,rows.size+1);rows.add(row)}
            row=mutableListOf()
        }
        var i=0
        while(i<text.length) {
            val c=text[i++]
            if(quote) {
                if(c!='"') field.append(c)
                else if(text.getOrNull(i)=='"') {field.append(c);i++}
                else {quote=false;ended=true}
            } else when(c) {
                ','->cell()
                '\r','\n'->{line();if(c=='\r' && text.getOrNull(i)=='\n') i++}
                '"'->{require(field.isEmpty() && !ended) {"CSV 引号位置错误"};quote=true}
                else->{require(!ended) {"CSV 分隔符错误"};field.append(c)}
            }
            require(field.length<=32767)
        }
        require(!quote) {"CSV 引号未闭合"}
        if(row.isNotEmpty() || field.isNotEmpty() || ended) line()
        return rows
    }
    private fun xml(bytes:ByteArray,visit:(Parser,Boolean)->Unit) {
        val p=Xml.newPullParser()
        p.setFeature(Parser.FEATURE_PROCESS_NAMESPACES,true)
        p.setInput(bytes.inputStream(),"UTF-8")
        var depth=0
        while(true) when(p.nextToken()) {
            Parser.DOCDECL->throw IllegalArgumentException("不支持含 DTD 的文档")
            Parser.START_TAG->{require(++depth<48);visit(p,true);if(p.eventType==Parser.END_TAG) depth--}
            Parser.END_TAG->{depth--;visit(p,false)}
            Parser.END_DOCUMENT->return
        }
    }
    private fun xlsx(data:ByteArray):Grid {
        val parts=HashMap<String,ByteArray>()
        var space=MAX*2
        ZipInputStream(data.inputStream()).use {zip->
            var count=0
            while(true) {
                val entry=zip.nextEntry?:break
                require(++count<=512)
                val bytes=zip.limited(space)
                space-=bytes.size
                if(entry.name in listOf("xl/sharedStrings.xml","xl/worksheets/sheet1.xml")) parts[entry.name]=bytes
            }
        }
        val shared=mutableListOf<String>()
        var value=StringBuilder()
        parts["xl/sharedStrings.xml"]?.let {bytes->xml(bytes) {p,start->
            when(p.name) {
                "si"->if(start) value=StringBuilder() else {require(shared.size<320064);shared.add(value.toString())}
                "t"->if(start) value.append(p.nextText())
            }
        }}
        val rows=mutableListOf<List<String>>()
        var row=mutableListOf<String>()
        var kind=""
        var index=0
        var chars=0
        xml(requireNotNull(parts["xl/worksheets/sheet1.xml"]) {"请选择 XLSX 第一张工作表或 UTF-8 CSV"}) {p,start->
            when(p.name) {
                "row"->if(start) row=mutableListOf() else if(row.any {it.isNotBlank()}) {checkRow(row,rows.size+1);rows.add(row)}
                "c"->if(start) {
                    value=StringBuilder()
                    kind=p.getAttributeValue(null,"t").orEmpty()
                    val col=p.getAttributeValue(null,"r").orEmpty().takeWhile {it in 'A'..'Z'}
                    require(col.length<=2)
                    index=if(col.isEmpty()) row.size else col.fold(0) {n,c->n*26+(c-'A'+1)}-1
                    require(index in row.size..63)
                } else {
                    while(row.size<index) row.add("")
                    val v=if(kind=="s") shared[value.toString().toInt()] else value.toString()
                    chars+=v.length;require(chars<=MAX);row.add(v)
                }
                "f"->throw IllegalArgumentException("请将公式粘贴为值")
                "v","t"->if(start) value.append(p.nextText())
            }
        }
        return rows
    }
    private fun col(i:Int):String=(if(i>=26) ('A'+(i/26-1)).toString() else "")+('A'+i%26)
    fun write(rows:Grid,excel:Boolean,out:OutputStream) {
        require(rows.isNotEmpty())
        rows.forEachIndexed {i,row->checkRow(row,i+1)}
        if(!excel) {
            out.bufferedWriter().apply {
                write("\uFEFF")
                rows.forEach {line->
                    write(line.joinToString(",") {s->
                        val raw=if(s.trimStart().firstOrNull() in listOf('=','+','-','@')) "'"+s else s
                        "\""+raw.replace("\"","\"\"")+"\""
                    });write("\r\n")
                }
                flush()
            }
            return
        }
        val main="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        val rel="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        val pkg="http://schemas.openxmlformats.org/package/2006/relationships"
        ZipOutputStream(out).use {zip->
            fun part(name:String,content:String) {
                zip.putNextEntry(ZipEntry(name));zip.write(content.toByteArray());zip.closeEntry()
            }
            part("[Content_Types].xml","""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            part("_rels/.rels","""<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            part("xl/workbook.xml","""<workbook xmlns="$main" xmlns:r="$rel"><sheets><sheet name="MedTrack" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            part("xl/_rels/workbook.xml.rels","""<Relationships xmlns="$pkg"><Relationship Id="rId1" Type="$rel/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
            val w=zip.bufferedWriter()
            w.write("""<worksheet xmlns="$main"><sheetData>""")
            rows.forEachIndexed {i,row->
                w.write("""<row r="${i+1}">""")
                row.forEachIndexed {j,s->
                    val v=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\r","&#13;")
                    w.write("""<c r="${col(j)}${i+1}" t="inlineStr"><is><t xml:space="preserve">$v</t></is></c>""")
                }
                w.write("</row>")
            }
            w.write("</sheetData></worksheet>");w.flush();zip.closeEntry()
        }
    }
}
