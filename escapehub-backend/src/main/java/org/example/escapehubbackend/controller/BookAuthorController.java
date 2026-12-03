package org.example.escapehubbackend.controller;

import org.example.escapehubbackend.external.BookAuthorLink;
import org.example.escapehubbackend.external.ExternalDataService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;


@RestController
@RequestMapping("/api/books")
public class BookAuthorController {

   private  final ExternalDataService  externalDataService;


   public BookAuthorController(ExternalDataService externalDataService){

    this.externalDataService = externalDataService;

}

 @GetMapping("/author")
public ResponseEntity<?> findAuthor(@RequestParam String query){

  Optional<BookAuthorLink> result= externalDataService.findBookAuthor(query);

  if (result.isEmpty()) {

return ResponseEntity.notFound() .build();

}
  return ResponseEntity.ok(result.get());
}

}

