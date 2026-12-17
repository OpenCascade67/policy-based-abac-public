package com.pap.web.dto.xacml;

import com.abac.xacml.XacmlFunction;
import com.abac.xacml.XacmlFunctions;
import com.abac.xacml.XacmlIds;
import com.abac.xacml.XacmlParam;

import java.util.List;

/** The XACML vocabulary the editor offers: data types, categories, functions, combining algorithms and common attributes. */
public record XacmlCatalogDto(
        List<XacmlIds.DataTypeName> dataTypes,
        List<XacmlIds.CategoryName> categories,
        List<FunctionDto> functions,
        List<XacmlIds.AlgorithmName> ruleCombiningAlgorithms,
        List<XacmlIds.AlgorithmName> policyCombiningAlgorithms,
        List<String> commonAttributes) {

    /**
     * @param maxArgs null when the function takes any number of arguments
     */
    public record FunctionDto(String id, String name, String group, String returnType, boolean returnsBag,
                              List<XacmlParam> parameters, boolean variadic, int minArgs, Integer maxArgs,
                              boolean higherOrder, boolean isPredicate, String signature) {

        static FunctionDto from(XacmlFunction f) {
            return new FunctionDto(f.id(), f.name(), f.group(), f.returnType(), f.returnsBag(), f.parameters(),
                    f.variadic(), f.minArgs(), f.maxArgs(), f.higherOrder(), f.isPredicate(), f.signature());
        }
    }

    public static XacmlCatalogDto create() {
        return new XacmlCatalogDto(
                XacmlIds.DataTypes.ALL,
                XacmlIds.Categories.ALL,
                XacmlFunctions.all().stream().map(FunctionDto::from).toList(),
                XacmlIds.Algorithms.RULE,
                XacmlIds.Algorithms.POLICY,
                XacmlIds.Attributes.COMMON);
    }
}
