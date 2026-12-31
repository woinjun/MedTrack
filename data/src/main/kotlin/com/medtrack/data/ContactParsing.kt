package com.medtrack.data

import com.medtrack.database.*

val contactColumns=listOf("姓名","医院","科室","职称","手机号","备注")
data class ContactDraft(val values:List<String>,val error:String?)
data class ContactBatch(val rows:List<List<String>>,val skipped:List<String>,val sameNames:Int,val drafts:List<ContactDraft>){
    fun corrected(index:Int,fields:List<String>):String {
        require(fields.size==6 && index in drafts.indices)
        return buildString {
            append(contactColumns.joinToString("\t"))
            drafts.forEachIndexed {i,draft->
                append('\n')
                append((if(i==index)fields else draft.values).joinToString("\t"){it.replace('\t',' ').replace('\n',' ').replace('\r',' ')})
            }
        }
    }
}

private val aliases=listOf(
    setOf("姓名","客户","客户姓名","医生","医生姓名","名字"),
    setOf("医院","医院名称","所属医院","所在医院","机构名称","单位"),
    setOf("科室","科室名称","所属科室","所在科室","部门"),
    setOf("职称","医生职称","职务","职位"),
    setOf("手机号","手机","电话","联系电话","手机号码","联系方式"),
    setOf("备注","说明","附注")
)
private val separators=Regex("""[\s　、;；|]+""")
private val phoneCleanup=Regex("""[\s　-]""")
private val numeric=Regex("""\+?\d{6,15}""")
private val institution=Regex("医院|卫生院|卫生服务|门诊部|诊所|医疗中心|妇幼保健院|疾控中心|人民院|附一院|附二院|附三院|[一二三四五六七八九十]医$|[一二三四五六七八九十]院$")
private val title=Regex("^(副|正|主治|住院|主管|主任|副主任|实习|执业|助理|科|副院|副科)?(医师|医生|教授|护士|护师|药师|技师|主任|主治|住院总|院长|副高|正高|副主任医|主任医)$")
private val department=Regex("(科|科室|门诊|急诊|病区|中心|内镜室|药房|护理部|ICU|CCU)$",RegexOption.IGNORE_CASE)

internal fun contactCells(line:String):List<String>{
    val clean=line.trim(' ','　','\uFEFF').replace("\u200B","")
    return when {
        '\t' in clean->clean.split('\t')
        ',' in clean || '，' in clean->clean.split(',', '，')
        else->clean.split(separators)
    }.map {it.trim().trim('"').trim()}
}

internal class ContactParsing(directory:Collection<DirectoryItem>,first:List<String>){
    private val known=directory.filter {it.kind in listOf(Kind.HOSPITAL,Kind.DEPARTMENT,Kind.TITLE)}
        .associate {it.name to when(it.kind){Kind.HOSPITAL->1;Kind.DEPARTMENT->2;else->3}}
    private fun column(label:String)=aliases.indexOfFirst {label in it}
    private val mapping=first.map {column(it)}
    val header=0 in mapping && 1 in mapping
    private fun guess(value:String):Int=known[value]?:when{
        numeric.matches(value.removePrefix("'").replace(phoneCleanup,""))->4
        title.containsMatchIn(value)->3
        institution.containsMatchIn(value)->1
        department.containsMatchIn(value)->2
        else->-1
    }
    fun parse(cells:List<String>):List<String>{
        val result=MutableList(6){""}
        val remaining=mutableListOf<Pair<Int,String>>()
        cells.forEachIndexed {index,cell->
            if(cell.isBlank())return@forEachIndexed
            val pair=cell.split(':','：',limit=2)
            val tagged=if(pair.size==2)column(pair.first().trim()) else -1
            val target=when{
                header->mapping.getOrNull(index)?:-1
                tagged>=0->tagged
                else->guess(cell)
            }
            val value=if(!header && tagged>=0)pair.last().trim() else cell
            if(target>=0 && result[target].isEmpty())result[target]=value
            else remaining.add(index to value)
        }
        for((i,value) in remaining){
            val slot=when{
                header->5
                i==5 && cells.size>=6 && result[0].isNotEmpty()->5
                i==4 && result[4].isEmpty() && value.any(Char::isDigit)->4
                result[0].isEmpty()->0
                result[1].isEmpty()->1
                i in 2..3 && result[i].isEmpty()->i
                result[2].isEmpty() && i<4->2
                else->5
            }
            result[slot]=listOf(result[slot],value).filter {it.isNotBlank()}.joinToString(" ")
        }
        result[4]=result[4].removePrefix("'").replace(phoneCleanup,"")
        return result
    }
}
