package de.jogy.tv

internal object GroupSettings {
    fun order(groups:List<String>,pinned:List<String>,hidden:Set<String>):List<String>{
        val available=groups.filterNot{it in hidden}
        val valid=pinned.distinct().filter{it in available}
        return valid+available.filterNot{it in valid}
    }
    fun visible(items:List<Channel>,hidden:Set<String>)=if(hidden.isEmpty())items else items.filterNot{it.group in hidden}
}
