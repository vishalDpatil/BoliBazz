# web/openapi.json (API contract the screens are generated from)

Part of the BoliBazz full-source export. Each file below is exact. Recreate with `python docs/rebuild/restore_from_docs.py <folder>` or copy by hand.

| File | Lines |
|---|---|
| `web/openapi.json` | 8824 |

<!-- FILE: web/openapi.json -->
### `web/openapi.json`
```json
{
  "openapi" : "3.1.0",
  "info" : {
    "title" : "OpenAPI definition",
    "version" : "v0"
  },
  "paths" : {
    "/api/v1/admin/organizers" : {
      "get" : {
        "operationId" : "list_1",
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/OrganizerRow"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "admin-controller" ]
      },
      "post" : {
        "operationId" : "create_1",
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CreateOrganizerRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "201" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/CreatedAccount"
                }
              }
            },
            "description" : "Created"
          }
        },
        "tags" : [ "admin-controller" ]
      }
    },
    "/api/v1/admin/organizers/{id}/disable" : {
      "post" : {
        "operationId" : "disable",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "admin-controller" ]
      }
    },
    "/api/v1/admin/organizers/{id}/enable" : {
      "post" : {
        "operationId" : "enable",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "admin-controller" ]
      }
    },
    "/api/v1/admin/organizers/{id}/reset-password" : {
      "post" : {
        "operationId" : "reset_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/CreatedAccount"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "admin-controller" ]
      }
    },
    "/api/v1/admin/tournaments" : {
      "get" : {
        "operationId" : "list_5",
        "parameters" : [ {
          "in" : "query",
          "name" : "ownerId",
          "required" : false,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/AdminTournament"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "admin-tournament-controller" ]
      }
    },
    "/api/v1/admin/tournaments/{tid}/delete" : {
      "post" : {
        "operationId" : "delete",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/AdminDeleteRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AdminDeleteResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "admin-tournament-controller" ]
      }
    },
    "/api/v1/auth/change-password" : {
      "post" : {
        "operationId" : "changePassword",
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ChangePasswordRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "auth-controller" ]
      }
    },
    "/api/v1/auth/login" : {
      "post" : {
        "operationId" : "login",
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/LoginRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/LoginResponse"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auth-controller" ]
      }
    },
    "/api/v1/auth/logout" : {
      "post" : {
        "operationId" : "logout",
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "auth-controller" ]
      }
    },
    "/api/v1/auth/me" : {
      "get" : {
        "operationId" : "me_1",
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Me"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auth-controller" ]
      }
    },
    "/api/v1/auth/scorer/login" : {
      "post" : {
        "operationId" : "scorerLogin",
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/LoginRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ScorerLoginResponse"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auth-controller" ]
      }
    },
    "/api/v1/register/{token}" : {
      "get" : {
        "operationId" : "info",
        "parameters" : [ {
          "in" : "path",
          "name" : "token",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/RegistrationInfo"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "registration-controller" ]
      },
      "post" : {
        "operationId" : "submit_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "token",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "name",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "phone",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "declaredBatting",
          "required" : false,
          "schema" : {
            "type" : "boolean",
            "default" : false
          }
        }, {
          "in" : "query",
          "name" : "declaredBowling",
          "required" : false,
          "schema" : {
            "type" : "boolean",
            "default" : false
          }
        }, {
          "in" : "query",
          "name" : "submittedBy",
          "required" : false,
          "schema" : {
            "type" : "string",
            "default" : "SELF"
          }
        }, {
          "in" : "query",
          "name" : "jerseySize",
          "required" : false,
          "schema" : {
            "type" : "string",
            "default" : "M"
          }
        } ],
        "requestBody" : {
          "content" : {
            "multipart/form-data" : {
              "schema" : {
                "type" : "object",
                "properties" : {
                  "photo" : {
                    "type" : "string",
                    "format" : "binary"
                  }
                }
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/RegisterResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "registration-controller" ]
      }
    },
    "/api/v1/scorer/fixtures" : {
      "get" : {
        "operationId" : "fixtures_1",
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/MatchView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring" : {
      "get" : {
        "operationId" : "view_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/abandon" : {
      "post" : {
        "operationId" : "abandon_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/balls" : {
      "post" : {
        "operationId" : "ball_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/BallRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/close-innings-1" : {
      "post" : {
        "operationId" : "closeInnings1_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/corrections" : {
      "post" : {
        "operationId" : "propose_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CorrectionProposeRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/CorrectionRequestView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/deliveries" : {
      "get" : {
        "operationId" : "deliveries_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/DeliveryView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/end-innings" : {
      "post" : {
        "operationId" : "endInnings_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/repeat-bowler-confirmation" : {
      "post" : {
        "operationId" : "repeatBowlerConfirmation_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RepeatBowlerConfirmationRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/resume" : {
      "post" : {
        "operationId" : "resume_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/roster" : {
      "get" : {
        "operationId" : "roster_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/RosterEntry"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/submit" : {
      "post" : {
        "operationId" : "submit_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/super-over/outcome" : {
      "post" : {
        "operationId" : "superOverOutcome_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SuperOverOutcomeRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/super-over/start" : {
      "post" : {
        "operationId" : "superOverStart_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SuperOverStartRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/suspend" : {
      "post" : {
        "operationId" : "suspend_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/toss" : {
      "post" : {
        "operationId" : "toss_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/TossRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/matches/{matchId}/scoring/walkover" : {
      "post" : {
        "operationId" : "walkover_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/WalkoverRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-scoring-controller" ]
      }
    },
    "/api/v1/scorer/me" : {
      "get" : {
        "operationId" : "me",
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ScorerHome"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scorer-controller" ]
      }
    },
    "/api/v1/templates" : {
      "get" : {
        "operationId" : "list_4",
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/TemplateSummary"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "template-controller" ]
      }
    },
    "/api/v1/templates/{id}" : {
      "delete" : {
        "operationId" : "delete_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "template-controller" ]
      },
      "get" : {
        "operationId" : "get_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TemplateSummary"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "template-controller" ]
      },
      "patch" : {
        "operationId" : "rename_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RenameRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TemplateSummary"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "template-controller" ]
      }
    },
    "/api/v1/tournaments" : {
      "get" : {
        "operationId" : "list",
        "parameters" : [ {
          "in" : "query",
          "name" : "status",
          "required" : false,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/TournamentSummary"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "post" : {
        "operationId" : "create",
        "parameters" : [ {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CreateTournamentRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TournamentDetail"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}" : {
      "delete" : {
        "operationId" : "delete_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "get" : {
        "operationId" : "get",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TournamentDetail"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "patch" : {
        "operationId" : "rename",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RenameRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TournamentDetail"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access" : {
      "get" : {
        "operationId" : "access",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AccessView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access/scorer" : {
      "post" : {
        "operationId" : "createScorer",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ScorerCreateRequest"
              }
            }
          }
        },
        "responses" : {
          "201" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Credentials"
                }
              }
            },
            "description" : "Created"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access/scorer/disable" : {
      "post" : {
        "operationId" : "disableScorer",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AccessView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access/scorer/enable" : {
      "post" : {
        "operationId" : "enableScorer",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AccessView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access/scorer/reset-password" : {
      "post" : {
        "operationId" : "resetScorer",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Credentials"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/access/viewer-code/regenerate" : {
      "post" : {
        "operationId" : "regenerate_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AccessView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants" : {
      "get" : {
        "operationId" : "list_3",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "query",
          "name" : "status",
          "required" : false,
          "schema" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/ApplicantView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/bulk-approve" : {
      "post" : {
        "operationId" : "bulkApprove",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/BulkApproveResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/pool" : {
      "get" : {
        "operationId" : "pool",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PoolStatus"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/refunds" : {
      "get" : {
        "operationId" : "refunds",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/RefundView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/replacement-list" : {
      "get" : {
        "operationId" : "replacementList",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/ReplacementCandidate"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}" : {
      "get" : {
        "operationId" : "get_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      },
      "patch" : {
        "operationId" : "update",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/UpdateApplicantRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/approve" : {
      "post" : {
        "operationId" : "approve",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ApproveRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/photo" : {
      "delete" : {
        "operationId" : "removePhoto",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      },
      "get" : {
        "operationId" : "photo",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      },
      "put" : {
        "operationId" : "setPhoto",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "multipart/form-data" : {
              "schema" : {
                "type" : "object",
                "properties" : {
                  "file" : {
                    "type" : "string",
                    "format" : "binary"
                  }
                },
                "required" : [ "file" ]
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/price-group" : {
      "patch" : {
        "operationId" : "priceGroup",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SetPriceGroupRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/ApplicantView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/reject" : {
      "post" : {
        "operationId" : "reject",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CloseRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AlreadyRecorded"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/release" : {
      "post" : {
        "operationId" : "release",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RefundRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AlreadyRecorded"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/verify-payment" : {
      "post" : {
        "operationId" : "verifyPayment",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AlreadyRecorded"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/applicants/{id}/withdraw" : {
      "post" : {
        "operationId" : "withdraw_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RefundRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AlreadyRecorded"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "applicant-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/archive" : {
      "post" : {
        "operationId" : "archive",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TournamentDetail"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction" : {
      "get" : {
        "operationId" : "get_3",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/history" : {
      "get" : {
        "operationId" : "history",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "query",
          "name" : "afterSeq",
          "required" : false,
          "schema" : {
            "type" : "integer",
            "format" : "int64",
            "default" : 0
          }
        }, {
          "in" : "query",
          "name" : "limit",
          "required" : false,
          "schema" : {
            "type" : "integer",
            "format" : "int32",
            "default" : 200
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/AuctionEventView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/lots/{lotId}/bids" : {
      "post" : {
        "operationId" : "bid",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "lotId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/AuctionBidRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/lots/{lotId}/close" : {
      "post" : {
        "operationId" : "close",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "lotId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionCloseResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/lots/{lotId}/undo" : {
      "post" : {
        "operationId" : "undo",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "lotId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/next" : {
      "post" : {
        "operationId" : "next",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/reset" : {
      "post" : {
        "operationId" : "reset",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ResetAuctionRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/start" : {
      "post" : {
        "operationId" : "start",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/auction/topups" : {
      "get" : {
        "operationId" : "topups",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/AuctionTopupActivationView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      },
      "post" : {
        "operationId" : "topUp",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/AuctionTopupRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/AuctionStateView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/exports/cards/players/{squadMemberId}.png" : {
      "get" : {
        "operationId" : "playerCard_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "squadMemberId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "export-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/exports/cards/teams/{teamId}.png" : {
      "get" : {
        "operationId" : "teamCard_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "export-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/exports/jersey-orders.xlsx" : {
      "get" : {
        "operationId" : "jerseyOrders",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "export-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/exports/squads.pdf" : {
      "get" : {
        "operationId" : "squadsPdf_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "export-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/exports/workbook.xlsx" : {
      "get" : {
        "operationId" : "workbook",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "export-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures" : {
      "get" : {
        "operationId" : "list_2",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/MatchView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures/regenerate" : {
      "post" : {
        "operationId" : "regenerate",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/RegenerateResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures/{matchId}" : {
      "patch" : {
        "operationId" : "updateSchedule",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/MatchScheduleRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures/{matchId}/lineups/{teamId}" : {
      "post" : {
        "operationId" : "submitLineup",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/LineupSubmitRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/LineupSubmitResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures/{matchId}/lineups/{teamId}/eligible-players" : {
      "get" : {
        "operationId" : "eligiblePlayers",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/EligiblePlayerView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/fixtures/{matchId}/walkover" : {
      "post" : {
        "operationId" : "walkover_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/WalkoverRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/leaderboards" : {
      "get" : {
        "operationId" : "leaderboards_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/LeaderboardsView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "standings-and-outlook-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring" : {
      "get" : {
        "operationId" : "view_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/abandon" : {
      "post" : {
        "operationId" : "abandon",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/balls" : {
      "post" : {
        "operationId" : "ball",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/BallRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/close-innings-1" : {
      "post" : {
        "operationId" : "closeInnings1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/confirm" : {
      "post" : {
        "operationId" : "confirm",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/corrections" : {
      "post" : {
        "operationId" : "propose",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CorrectionProposeRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/CorrectionRequestView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/corrections/{id}/decide" : {
      "post" : {
        "operationId" : "decide",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/CorrectionDecideRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/CorrectionRequestView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/deliveries" : {
      "get" : {
        "operationId" : "deliveries_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/DeliveryView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/end-innings" : {
      "post" : {
        "operationId" : "endInnings",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/overs" : {
      "post" : {
        "operationId" : "overs",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/OversRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/reopen" : {
      "post" : {
        "operationId" : "reopen",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/reopen/winner" : {
      "post" : {
        "operationId" : "replaceWinner",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReplaceWinnerRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/repeat-bowler-confirmation" : {
      "post" : {
        "operationId" : "repeatBowlerConfirmation",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RepeatBowlerConfirmationRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/resume" : {
      "post" : {
        "operationId" : "resume",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/return" : {
      "post" : {
        "operationId" : "returnScorecard",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/roster" : {
      "get" : {
        "operationId" : "roster",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/RosterEntry"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/submit" : {
      "post" : {
        "operationId" : "submit",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/super-over/outcome" : {
      "post" : {
        "operationId" : "superOverOutcome",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SuperOverOutcomeRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/super-over/start" : {
      "post" : {
        "operationId" : "superOverStart",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SuperOverStartRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/suspend" : {
      "post" : {
        "operationId" : "suspend",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ReasonRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/toss" : {
      "post" : {
        "operationId" : "toss",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/TossRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/matches/{matchId}/scoring/walkover" : {
      "post" : {
        "operationId" : "walkover",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/WalkoverRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/MatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/outlook" : {
      "get" : {
        "operationId" : "outlook_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/QualificationOutlookView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "standings-and-outlook-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/price-groups" : {
      "get" : {
        "operationId" : "priceGroups",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/PriceGroup"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "post" : {
        "operationId" : "addPriceGroup",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/PriceGroupRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "201" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PriceGroup"
                }
              }
            },
            "description" : "Created"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/price-groups/{groupId}" : {
      "delete" : {
        "operationId" : "deletePriceGroup",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "groupId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "patch" : {
        "operationId" : "updatePriceGroup",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "groupId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/PriceGroupRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PriceGroup"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/progress" : {
      "get" : {
        "operationId" : "progress",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Progress"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/rules" : {
      "get" : {
        "operationId" : "rules",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/RulesView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "put" : {
        "operationId" : "saveRules",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "confirmTeamRemoval",
          "required" : false,
          "schema" : {
            "type" : "boolean",
            "default" : false
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/Rules"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/RulesView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/rules/preview" : {
      "post" : {
        "operationId" : "preview",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/Rules"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Preview"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/save-as-template" : {
      "post" : {
        "operationId" : "saveAsTemplate",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SaveRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "201" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TemplateSummary"
                }
              }
            },
            "description" : "Created"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/squads" : {
      "get" : {
        "operationId" : "squads_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/SquadView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "squad-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/squads/members/{memberId}/replace" : {
      "post" : {
        "operationId" : "replace",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "memberId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "Idempotency-Key",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SquadReplaceRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/SquadReplaceResult"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "squad-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/squads/members/{memberId}/replacement-candidates" : {
      "get" : {
        "operationId" : "replacementCandidates",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "memberId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/SquadReplacementCandidate"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "squad-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/squads/members/{memberId}/withdraw" : {
      "post" : {
        "operationId" : "withdraw",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "memberId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/SquadWithdrawRequest"
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/SquadAlreadyRecorded"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "squad-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/squads/teams/{teamId}/purse-history" : {
      "get" : {
        "operationId" : "purseHistory",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/SquadPurseEntryView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "squad-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/standings" : {
      "get" : {
        "operationId" : "standings_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/StandingsRow"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "standings-and-outlook-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/standings/detail" : {
      "get" : {
        "operationId" : "detailedStandings",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/StandingsDetailView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "standings-and-outlook-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/standings/draw" : {
      "post" : {
        "operationId" : "recordDraw",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/RecordDrawRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/StandingsDetailView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "standings-and-outlook-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/teams" : {
      "get" : {
        "operationId" : "teams",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/TeamView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/teams/{teamId}" : {
      "patch" : {
        "operationId" : "updateTeam",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "header",
          "name" : "If-Match",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/TeamUpdateRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TeamView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/teams/{teamId}/logo" : {
      "delete" : {
        "operationId" : "removeLogo",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TeamView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "get" : {
        "operationId" : "logo",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      },
      "put" : {
        "operationId" : "setLogo",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        }, {
          "in" : "path",
          "name" : "teamId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "requestBody" : {
          "content" : {
            "multipart/form-data" : {
              "schema" : {
                "type" : "object",
                "properties" : {
                  "file" : {
                    "type" : "string",
                    "format" : "binary"
                  }
                },
                "required" : [ "file" ]
              }
            }
          }
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TeamView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/tournaments/{tid}/unarchive" : {
      "post" : {
        "operationId" : "unarchive",
        "parameters" : [ {
          "in" : "path",
          "name" : "tid",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/TournamentDetail"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "tournament-controller" ]
      }
    },
    "/api/v1/viewer/resolve" : {
      "post" : {
        "operationId" : "resolve",
        "requestBody" : {
          "content" : {
            "application/json" : {
              "schema" : {
                "$ref" : "#/components/schemas/ResolveRequest"
              }
            }
          },
          "required" : true
        },
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/Resolved"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}" : {
      "get" : {
        "operationId" : "summary",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PublicSummary"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/applicants/{id}/photo" : {
      "get" : {
        "operationId" : "applicantPhoto",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "id",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/auction" : {
      "get" : {
        "operationId" : "auction",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "afterSeq",
          "required" : false,
          "schema" : {
            "type" : "integer",
            "format" : "int64",
            "default" : 0
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PublicAuctionView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/auction/lot-photo" : {
      "get" : {
        "operationId" : "lotPhoto",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/exports/cards/players/{squadMemberId}.png" : {
      "get" : {
        "operationId" : "playerCard",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "squadMemberId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-export-controller" ]
      }
    },
    "/api/v1/viewer/{code}/exports/cards/teams/{position}.png" : {
      "get" : {
        "operationId" : "teamCard",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "position",
          "required" : true,
          "schema" : {
            "type" : "integer",
            "format" : "int32"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-export-controller" ]
      }
    },
    "/api/v1/viewer/{code}/exports/squads.pdf" : {
      "get" : {
        "operationId" : "squadsPdf",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-export-controller" ]
      }
    },
    "/api/v1/viewer/{code}/fixtures" : {
      "get" : {
        "operationId" : "fixtures",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PublicFixturesView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "fixture-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/leaderboards" : {
      "get" : {
        "operationId" : "leaderboards",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/LeaderboardsView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-standings-controller" ]
      }
    },
    "/api/v1/viewer/{code}/matches/{matchId}/scoring" : {
      "get" : {
        "operationId" : "view",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/PublicMatchScoringView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/matches/{matchId}/scoring/deliveries" : {
      "get" : {
        "operationId" : "deliveries",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "matchId",
          "required" : true,
          "schema" : {
            "type" : "string",
            "format" : "uuid"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/PublicDeliveryView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "scoring-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/outlook" : {
      "get" : {
        "operationId" : "outlook",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/QualificationOutlookView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-standings-controller" ]
      }
    },
    "/api/v1/viewer/{code}/squads" : {
      "get" : {
        "operationId" : "squads",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/PublicSquadView"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "auction-viewer-controller" ]
      }
    },
    "/api/v1/viewer/{code}/standings" : {
      "get" : {
        "operationId" : "standings",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "array",
                  "items" : {
                    "$ref" : "#/components/schemas/StandingsRow"
                  }
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-standings-controller" ]
      }
    },
    "/api/v1/viewer/{code}/standings/detail" : {
      "get" : {
        "operationId" : "standingsDetail",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "$ref" : "#/components/schemas/StandingsDetailView"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "public-standings-controller" ]
      }
    },
    "/api/v1/viewer/{code}/stream" : {
      "get" : {
        "operationId" : "stream",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "header",
          "name" : "Last-Event-ID",
          "required" : false,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "query",
          "name" : "afterSeq",
          "required" : false,
          "schema" : {
            "type" : "integer",
            "format" : "int64"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "text/event-stream" : {
                "schema" : {
                  "$ref" : "#/components/schemas/SseEmitter"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "viewer-stream-controller" ]
      }
    },
    "/api/v1/viewer/{code}/teams/{position}/logo" : {
      "get" : {
        "operationId" : "logo_1",
        "parameters" : [ {
          "in" : "path",
          "name" : "code",
          "required" : true,
          "schema" : {
            "type" : "string"
          }
        }, {
          "in" : "path",
          "name" : "position",
          "required" : true,
          "schema" : {
            "type" : "integer",
            "format" : "int32"
          }
        } ],
        "responses" : {
          "200" : {
            "content" : {
              "*/*" : {
                "schema" : {
                  "type" : "string",
                  "format" : "byte"
                }
              }
            },
            "description" : "OK"
          }
        },
        "tags" : [ "viewer-controller" ]
      }
    }
  },
  "components" : {
    "schemas" : {
      "AccessView" : {
        "type" : "object",
        "properties" : {
          "registrationUrl" : {
            "type" : "string"
          },
          "scorer" : {
            "$ref" : "#/components/schemas/ScorerView"
          },
          "viewerCode" : {
            "type" : "string"
          }
        }
      },
      "AdminDeleteRequest" : {
        "type" : "object",
        "properties" : {
          "confirmName" : {
            "type" : "string"
          },
          "reason" : {
            "type" : "string"
          }
        }
      },
      "AdminDeleteResult" : {
        "type" : "object",
        "properties" : {
          "backupFile" : {
            "type" : "string"
          },
          "exportFile" : {
            "type" : "string"
          }
        }
      },
      "AdminTournament" : {
        "type" : "object",
        "properties" : {
          "createdAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          },
          "ownerId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "ownerUsername" : {
            "type" : "string"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          }
        }
      },
      "AlreadyRecorded" : {
        "type" : "object",
        "properties" : {
          "alreadyRecorded" : {
            "type" : "boolean"
          },
          "applicant" : {
            "$ref" : "#/components/schemas/ApplicantView"
          }
        }
      },
      "ApplicantView" : {
        "type" : "object",
        "properties" : {
          "approvedRole" : {
            "type" : "string"
          },
          "closedReason" : {
            "type" : "string"
          },
          "createdAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "declaredBatting" : {
            "type" : "boolean"
          },
          "declaredBowling" : {
            "type" : "boolean"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "jerseySize" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "phone" : {
            "type" : "string"
          },
          "photoUrl" : {
            "type" : "string"
          },
          "priceGroupId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "status" : {
            "type" : "string"
          },
          "submittedBy" : {
            "type" : "string"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "ApproveRequest" : {
        "type" : "object",
        "properties" : {
          "priceGroupId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "role" : {
            "type" : "string"
          }
        }
      },
      "AuctionAutomaticSale" : {
        "type" : "object",
        "properties" : {
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "applicantName" : {
            "type" : "string"
          },
          "price" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "AuctionBidRequest" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "AuctionBidView" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "bidId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "createdAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "status" : {
            "type" : "string"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "AuctionCloseResult" : {
        "type" : "object",
        "properties" : {
          "automaticSales" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/AuctionAutomaticSale"
            }
          },
          "state" : {
            "$ref" : "#/components/schemas/AuctionStateView"
          }
        }
      },
      "AuctionEventView" : {
        "type" : "object",
        "properties" : {
          "actorId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "actorType" : {
            "type" : "string"
          },
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "applicantName" : {
            "type" : "string"
          },
          "at" : {
            "type" : "string",
            "format" : "date-time"
          },
          "lotId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "message" : {
            "type" : "string"
          },
          "reasonCode" : {
            "type" : "string"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "seq" : {
            "type" : "integer",
            "format" : "int64"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "type" : {
            "type" : "string"
          }
        }
      },
      "AuctionHighestBid" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "AuctionLotView" : {
        "type" : "object",
        "properties" : {
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "bids" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/AuctionBidView"
            }
          },
          "highestBid" : {
            "$ref" : "#/components/schemas/AuctionHighestBid"
          },
          "lotId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          },
          "nextValidBid" : {
            "type" : "integer",
            "format" : "int32"
          },
          "openingPrice" : {
            "type" : "integer",
            "format" : "int32"
          },
          "photoUrl" : {
            "type" : "string"
          },
          "priceGroup" : {
            "type" : "string"
          },
          "role" : {
            "type" : "string"
          }
        }
      },
      "AuctionRoleLimit" : {
        "type" : "object",
        "properties" : {
          "max" : {
            "type" : "integer",
            "format" : "int32"
          },
          "min" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "AuctionSetProgress" : {
        "type" : "object",
        "properties" : {
          "left" : {
            "type" : "integer",
            "format" : "int32"
          },
          "role" : {
            "type" : "string"
          },
          "total" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "AuctionStateView" : {
        "type" : "object",
        "properties" : {
          "currentRole" : {
            "type" : "string"
          },
          "lot" : {
            "$ref" : "#/components/schemas/AuctionLotView"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "setProgress" : {
            "$ref" : "#/components/schemas/AuctionSetProgress"
          },
          "status" : {
            "type" : "string"
          },
          "teams" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/AuctionTeamView"
            }
          },
          "topups" : {
            "$ref" : "#/components/schemas/AuctionTopupsView"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "AuctionTeamView" : {
        "type" : "object",
        "properties" : {
          "blockedCode" : {
            "type" : "string"
          },
          "blockedMessage" : {
            "type" : "string"
          },
          "filled" : {
            "type" : "integer",
            "format" : "int32"
          },
          "logoUrl" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "pointsLeft" : {
            "type" : "integer",
            "format" : "int32"
          },
          "roleCounts" : {
            "type" : "object",
            "additionalProperties" : {
              "type" : "integer",
              "format" : "int32"
            }
          },
          "roleLimits" : {
            "type" : "object",
            "additionalProperties" : {
              "$ref" : "#/components/schemas/AuctionRoleLimit"
            }
          },
          "squadSize" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "AuctionTopupActivationView" : {
        "type" : "object",
        "properties" : {
          "activatedAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "feeInr" : {
            "type" : "integer",
            "format" : "int32"
          },
          "points" : {
            "type" : "integer",
            "format" : "int32"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "seq" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "AuctionTopupRequest" : {
        "type" : "object",
        "properties" : {
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "AuctionTopupsView" : {
        "type" : "object",
        "properties" : {
          "max" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pointsPerTeam" : {
            "type" : "integer",
            "format" : "int32"
          },
          "used" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "BallRequest" : {
        "type" : "object",
        "properties" : {
          "ballNumber" : {
            "type" : "integer",
            "format" : "int32"
          },
          "bowlerSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "control" : {
            "type" : "string"
          },
          "dismissal" : {
            "type" : "string"
          },
          "dismissedSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "nonStrikerAfter" : {
            "type" : "string",
            "format" : "uuid"
          },
          "nonStrikerSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "strikerAfter" : {
            "type" : "string",
            "format" : "uuid"
          },
          "strikerSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "BattingLeaderView" : {
        "type" : "object",
        "properties" : {
          "ballsFaced" : {
            "type" : "integer",
            "format" : "int32"
          },
          "matchLines" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PlayerMatchLine"
            }
          },
          "matches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "ones" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playerName" : {
            "type" : "string"
          },
          "rank" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "strikeRate" : {
            "type" : "number",
            "format" : "double"
          },
          "teamName" : {
            "type" : "string"
          },
          "twos" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "BowlingLeaderView" : {
        "type" : "object",
        "properties" : {
          "dots" : {
            "type" : "integer",
            "format" : "int32"
          },
          "economy" : {
            "type" : "number",
            "format" : "double"
          },
          "legalBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "matchLines" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PlayerMatchLine"
            }
          },
          "matches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "noBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playerName" : {
            "type" : "string"
          },
          "rank" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsConceded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          },
          "wides" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "BulkApproveResult" : {
        "type" : "object",
        "properties" : {
          "approvedCount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "skippedCount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "verifiedCount" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "ChangePasswordRequest" : {
        "type" : "object",
        "properties" : {
          "currentPassword" : {
            "type" : "string"
          },
          "newPassword" : {
            "type" : "string"
          }
        }
      },
      "CloseRequest" : {
        "type" : "object",
        "properties" : {
          "reason" : {
            "type" : "string"
          }
        }
      },
      "CorrectionDecideRequest" : {
        "type" : "object",
        "properties" : {
          "approve" : {
            "type" : "boolean"
          },
          "approveVoid" : {
            "type" : "boolean"
          }
        }
      },
      "CorrectionProposeRequest" : {
        "type" : "object",
        "properties" : {
          "deliveryId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "proposedChange" : {
            "type" : "object",
            "additionalProperties" : { }
          },
          "reason" : {
            "type" : "string"
          }
        }
      },
      "CorrectionRequestView" : {
        "type" : "object",
        "properties" : {
          "classification" : {
            "type" : "string"
          },
          "deliveryId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "original" : {
            "type" : "object",
            "additionalProperties" : { }
          },
          "proposed" : {
            "type" : "object",
            "additionalProperties" : { }
          },
          "proposedBy" : {
            "type" : "string"
          },
          "reason" : {
            "type" : "string"
          },
          "requiresVoidApproval" : {
            "type" : "boolean"
          },
          "status" : {
            "type" : "string"
          }
        }
      },
      "CreateOrganizerRequest" : {
        "type" : "object",
        "properties" : {
          "displayName" : {
            "type" : "string"
          },
          "phone" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "CreateTournamentRequest" : {
        "type" : "object",
        "properties" : {
          "includeTeams" : {
            "type" : "boolean"
          },
          "name" : {
            "type" : "string"
          },
          "source" : {
            "$ref" : "#/components/schemas/Source"
          }
        }
      },
      "CreatedAccount" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "temporaryPassword" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "Credentials" : {
        "type" : "object",
        "properties" : {
          "temporaryPassword" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "DeliveryView" : {
        "type" : "object",
        "properties" : {
          "ballInOver" : {
            "type" : "integer",
            "format" : "int32"
          },
          "control" : {
            "type" : "string"
          },
          "dismissalType" : {
            "type" : "string"
          },
          "dismissedSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "enteredBy" : {
            "type" : "string"
          },
          "freeHit" : {
            "type" : "boolean"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "innings" : {
            "type" : "string"
          },
          "isLegal" : {
            "type" : "boolean"
          },
          "overNumber" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsBatter" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsExtra" : {
            "type" : "integer",
            "format" : "int32"
          },
          "sequence" : {
            "type" : "integer",
            "format" : "int32"
          },
          "voided" : {
            "type" : "boolean"
          }
        }
      },
      "EligiblePlayerView" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          },
          "photoUrl" : {
            "type" : "string"
          },
          "role" : {
            "type" : "string"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "Impact" : {
        "type" : "object",
        "properties" : {
          "auctionPoints" : {
            "type" : "integer",
            "format" : "int64"
          },
          "bowlersNeeded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "knockoutMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "knockoutRounds" : {
            "type" : "integer",
            "format" : "int32"
          },
          "leagueMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "leagueRounds" : {
            "type" : "integer",
            "format" : "int32"
          },
          "maxTopupPointsPerTeam" : {
            "type" : "integer",
            "format" : "int64"
          },
          "minimumSpend" : {
            "type" : "integer",
            "format" : "int64"
          },
          "playoffMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "requiredPool" : {
            "type" : "integer",
            "format" : "int32"
          },
          "rolePool" : {
            "$ref" : "#/components/schemas/RolePool"
          },
          "totalMatches" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "LeaderboardsView" : {
        "type" : "object",
        "properties" : {
          "mostRuns" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/BattingLeaderView"
            }
          },
          "mostWickets" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/BowlingLeaderView"
            }
          },
          "mvp" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/MvpLeaderView"
            }
          }
        }
      },
      "LineupSubmitRequest" : {
        "type" : "object",
        "properties" : {
          "squadMemberIds" : {
            "type" : "array",
            "items" : {
              "type" : "string",
              "format" : "uuid"
            }
          }
        }
      },
      "LineupSubmitResult" : {
        "type" : "object",
        "properties" : {
          "accepted" : {
            "type" : "integer",
            "format" : "int32"
          },
          "match" : {
            "$ref" : "#/components/schemas/MatchView"
          },
          "repeatBowlerNeeded" : {
            "type" : "boolean"
          },
          "requiredSize" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "Lock" : {
        "type" : "object",
        "properties" : {
          "locked" : {
            "type" : "boolean"
          },
          "reason" : {
            "type" : "string"
          }
        }
      },
      "LoginRequest" : {
        "type" : "object",
        "properties" : {
          "password" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "LoginResponse" : {
        "type" : "object",
        "properties" : {
          "mustChangePassword" : {
            "type" : "boolean"
          },
          "user" : {
            "$ref" : "#/components/schemas/Me"
          }
        }
      },
      "MatchBatterLine" : {
        "type" : "object",
        "properties" : {
          "ballsFaced" : {
            "type" : "integer",
            "format" : "int32"
          },
          "dismissalSummary" : {
            "type" : "string"
          },
          "ones" : {
            "type" : "integer",
            "format" : "int32"
          },
          "out" : {
            "type" : "boolean"
          },
          "playerName" : {
            "type" : "string"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "twos" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "MatchBowlerLine" : {
        "type" : "object",
        "properties" : {
          "dots" : {
            "type" : "integer",
            "format" : "int32"
          },
          "legalBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "noBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playerName" : {
            "type" : "string"
          },
          "runsConceded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          },
          "wides" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "MatchScheduleRequest" : {
        "type" : "object",
        "properties" : {
          "court" : {
            "type" : "string"
          },
          "date" : {
            "type" : "string",
            "format" : "date"
          },
          "time" : {
            "type" : "string",
            "format" : "time-local"
          }
        }
      },
      "MatchScoringView" : {
        "type" : "object",
        "properties" : {
          "battingTeamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "bowler" : {
            "type" : "string",
            "format" : "uuid"
          },
          "currentInnings" : {
            "type" : "string"
          },
          "freeHitPending" : {
            "type" : "boolean"
          },
          "matchId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "nonStriker" : {
            "type" : "string",
            "format" : "uuid"
          },
          "oversLimit" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pendingCorrection" : {
            "$ref" : "#/components/schemas/CorrectionRequestView"
          },
          "repeatBowlerConfirmationNeeded" : {
            "type" : "boolean"
          },
          "score" : {
            "$ref" : "#/components/schemas/ScoreView"
          },
          "status" : {
            "type" : "string"
          },
          "striker" : {
            "type" : "string",
            "format" : "uuid"
          },
          "target" : {
            "type" : "integer",
            "format" : "int32"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "MatchTeamRef" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "MatchView" : {
        "type" : "object",
        "properties" : {
          "awayPlaceholder" : {
            "type" : "string"
          },
          "awayTeam" : {
            "$ref" : "#/components/schemas/MatchTeamRef"
          },
          "bye" : {
            "type" : "boolean"
          },
          "court" : {
            "type" : "string"
          },
          "date" : {
            "type" : "string",
            "format" : "date"
          },
          "homePlaceholder" : {
            "type" : "string"
          },
          "homeTeam" : {
            "$ref" : "#/components/schemas/MatchTeamRef"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "repeatBowlerTeam" : {
            "$ref" : "#/components/schemas/MatchTeamRef"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "slotLabel" : {
            "type" : "string"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          },
          "time" : {
            "type" : "string",
            "format" : "time-local"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          },
          "walkoverReason" : {
            "type" : "string"
          },
          "winnerTeam" : {
            "$ref" : "#/components/schemas/MatchTeamRef"
          }
        }
      },
      "Me" : {
        "type" : "object",
        "properties" : {
          "displayName" : {
            "type" : "string"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "mustChangePassword" : {
            "type" : "boolean"
          },
          "roles" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "tournamentId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "Milestones" : {
        "type" : "object",
        "properties" : {
          "auctionStartedAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "firstOfficialLeagueResultAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "firstOfficialResultAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "firstPaymentVerifiedAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "firstTossAt" : {
            "type" : "string",
            "format" : "date-time"
          }
        }
      },
      "MvpLeaderView" : {
        "type" : "object",
        "properties" : {
          "dots" : {
            "type" : "integer",
            "format" : "int32"
          },
          "matchLines" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PlayerMatchLine"
            }
          },
          "matches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mvpPoints" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playerName" : {
            "type" : "string"
          },
          "rank" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "NextStep" : {
        "type" : "object",
        "properties" : {
          "label" : {
            "type" : "string"
          },
          "link" : {
            "type" : "string"
          }
        }
      },
      "NrrMarginHint" : {
        "type" : "object",
        "properties" : {
          "chaseWithinOvers" : {
            "type" : "string"
          },
          "minWinMarginRuns" : {
            "type" : "integer",
            "format" : "int32"
          },
          "referenceScore" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "OrganizerRow" : {
        "type" : "object",
        "properties" : {
          "displayName" : {
            "type" : "string"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "lastSignInAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "platformAdmin" : {
            "type" : "boolean"
          },
          "status" : {
            "type" : "string"
          },
          "tournaments" : {
            "type" : "integer",
            "format" : "int32"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "OversRequest" : {
        "type" : "object",
        "properties" : {
          "overs" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "PlayerMatchLine" : {
        "type" : "object",
        "properties" : {
          "ballsFaced" : {
            "type" : "integer",
            "format" : "int32"
          },
          "dismissalSummary" : {
            "type" : "string"
          },
          "dots" : {
            "type" : "integer",
            "format" : "int32"
          },
          "legalBallsBowled" : {
            "type" : "integer",
            "format" : "int32"
          },
          "matchId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "matchLabel" : {
            "type" : "string"
          },
          "mvpPoints" : {
            "type" : "integer",
            "format" : "int32"
          },
          "noBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "ones" : {
            "type" : "integer",
            "format" : "int32"
          },
          "out" : {
            "type" : "boolean"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsConceded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "twos" : {
            "type" : "integer",
            "format" : "int32"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          },
          "wides" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "PoolStatus" : {
        "type" : "object",
        "properties" : {
          "approvedCount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "byRole" : {
            "type" : "object",
            "additionalProperties" : {
              "$ref" : "#/components/schemas/RoleStatus"
            }
          },
          "requiredPool" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "Preview" : {
        "type" : "object",
        "properties" : {
          "changes" : {
            "type" : "object",
            "additionalProperties" : {
              "type" : "array",
              "items" : { }
            }
          },
          "impact" : {
            "$ref" : "#/components/schemas/Impact"
          },
          "violations" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/Violation"
            }
          },
          "warnings" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/Violation"
            }
          }
        }
      },
      "PriceGroup" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          },
          "price" : {
            "type" : "integer",
            "format" : "int32"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "PriceGroupRequest" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          },
          "price" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "Progress" : {
        "type" : "object",
        "properties" : {
          "items" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/ProgressItem"
            }
          },
          "nextStep" : {
            "$ref" : "#/components/schemas/NextStep"
          }
        }
      },
      "ProgressItem" : {
        "type" : "object",
        "properties" : {
          "detail" : {
            "type" : "string"
          },
          "done" : {
            "type" : "boolean"
          },
          "key" : {
            "type" : "string"
          },
          "label" : {
            "type" : "string"
          },
          "link" : {
            "type" : "string"
          }
        }
      },
      "PublicAuctionBid" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "PublicAuctionEventView" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "applicantName" : {
            "type" : "string"
          },
          "at" : {
            "type" : "string",
            "format" : "date-time"
          },
          "message" : {
            "type" : "string"
          },
          "seq" : {
            "type" : "integer",
            "format" : "int64"
          },
          "teamName" : {
            "type" : "string"
          },
          "type" : {
            "type" : "string"
          }
        }
      },
      "PublicAuctionHighestBid" : {
        "type" : "object",
        "properties" : {
          "amount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "PublicAuctionLotView" : {
        "type" : "object",
        "properties" : {
          "highestBid" : {
            "$ref" : "#/components/schemas/PublicAuctionHighestBid"
          },
          "name" : {
            "type" : "string"
          },
          "openingPrice" : {
            "type" : "integer",
            "format" : "int32"
          },
          "photoUrl" : {
            "type" : "string"
          },
          "priceGroup" : {
            "type" : "string"
          },
          "role" : {
            "type" : "string"
          }
        }
      },
      "PublicAuctionSetProgress" : {
        "type" : "object",
        "properties" : {
          "left" : {
            "type" : "integer",
            "format" : "int32"
          },
          "role" : {
            "type" : "string"
          },
          "total" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "PublicAuctionTeamView" : {
        "type" : "object",
        "properties" : {
          "filled" : {
            "type" : "integer",
            "format" : "int32"
          },
          "logoUrl" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "pointsLeft" : {
            "type" : "integer",
            "format" : "int32"
          },
          "roleCounts" : {
            "type" : "object",
            "additionalProperties" : {
              "type" : "integer",
              "format" : "int32"
            }
          },
          "roleLimits" : {
            "type" : "object",
            "additionalProperties" : {
              "$ref" : "#/components/schemas/AuctionRoleLimit"
            }
          },
          "squadSize" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "PublicAuctionView" : {
        "type" : "object",
        "properties" : {
          "events" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicAuctionEventView"
            }
          },
          "lastBids" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicAuctionBid"
            }
          },
          "latestSeq" : {
            "type" : "integer",
            "format" : "int64"
          },
          "lot" : {
            "$ref" : "#/components/schemas/PublicAuctionLotView"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "setProgress" : {
            "$ref" : "#/components/schemas/PublicAuctionSetProgress"
          },
          "status" : {
            "type" : "string"
          },
          "teams" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicAuctionTeamView"
            }
          }
        }
      },
      "PublicDeliveryView" : {
        "type" : "object",
        "properties" : {
          "ballInOver" : {
            "type" : "integer",
            "format" : "int32"
          },
          "control" : {
            "type" : "string"
          },
          "dismissalType" : {
            "type" : "string"
          },
          "dismissedSquadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "freeHit" : {
            "type" : "boolean"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "innings" : {
            "type" : "string"
          },
          "isLegal" : {
            "type" : "boolean"
          },
          "overNumber" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsBatter" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsExtra" : {
            "type" : "integer",
            "format" : "int32"
          },
          "sequence" : {
            "type" : "integer",
            "format" : "int32"
          },
          "voided" : {
            "type" : "boolean"
          }
        }
      },
      "PublicFixturesView" : {
        "type" : "object",
        "properties" : {
          "matches" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicMatchView"
            }
          }
        }
      },
      "PublicMatchScoringView" : {
        "type" : "object",
        "properties" : {
          "awayTeamName" : {
            "type" : "string"
          },
          "battingCard" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/MatchBatterLine"
            }
          },
          "battingTeamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "battingTeamName" : {
            "type" : "string"
          },
          "bowler" : {
            "type" : "string",
            "format" : "uuid"
          },
          "bowlerName" : {
            "type" : "string"
          },
          "bowlingCard" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/MatchBowlerLine"
            }
          },
          "bowlingTeamName" : {
            "type" : "string"
          },
          "currentInnings" : {
            "type" : "string"
          },
          "freeHitPending" : {
            "type" : "boolean"
          },
          "homeTeamName" : {
            "type" : "string"
          },
          "lastSixBalls" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "matchId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "nonStriker" : {
            "type" : "string",
            "format" : "uuid"
          },
          "nonStrikerName" : {
            "type" : "string"
          },
          "oversLimit" : {
            "type" : "integer",
            "format" : "int32"
          },
          "score" : {
            "$ref" : "#/components/schemas/ScoreView"
          },
          "status" : {
            "type" : "string"
          },
          "statusMessage" : {
            "type" : "string"
          },
          "striker" : {
            "type" : "string",
            "format" : "uuid"
          },
          "strikerName" : {
            "type" : "string"
          },
          "target" : {
            "type" : "integer",
            "format" : "int32"
          },
          "topPerformer" : {
            "$ref" : "#/components/schemas/TopPerformer"
          }
        }
      },
      "PublicMatchTeamRef" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          }
        }
      },
      "PublicMatchView" : {
        "type" : "object",
        "properties" : {
          "awayPlaceholder" : {
            "type" : "string"
          },
          "awayTeam" : {
            "$ref" : "#/components/schemas/PublicMatchTeamRef"
          },
          "bye" : {
            "type" : "boolean"
          },
          "court" : {
            "type" : "string"
          },
          "date" : {
            "type" : "string",
            "format" : "date"
          },
          "homePlaceholder" : {
            "type" : "string"
          },
          "homeTeam" : {
            "$ref" : "#/components/schemas/PublicMatchTeamRef"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "lineupSet" : {
            "type" : "boolean"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "slotLabel" : {
            "type" : "string"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          },
          "time" : {
            "type" : "string",
            "format" : "time-local"
          },
          "walkoverReason" : {
            "type" : "string"
          },
          "winnerTeam" : {
            "$ref" : "#/components/schemas/PublicMatchTeamRef"
          }
        }
      },
      "PublicSquadMemberView" : {
        "type" : "object",
        "properties" : {
          "acquiredVia" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "price" : {
            "type" : "integer",
            "format" : "int32"
          },
          "role" : {
            "type" : "string"
          },
          "shareCardPath" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          }
        }
      },
      "PublicSquadView" : {
        "type" : "object",
        "properties" : {
          "logoUrl" : {
            "type" : "string"
          },
          "members" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicSquadMemberView"
            }
          },
          "teamCardPath" : {
            "type" : "string"
          },
          "teamName" : {
            "type" : "string"
          }
        }
      },
      "PublicSummary" : {
        "type" : "object",
        "properties" : {
          "asOf" : {
            "type" : "string",
            "format" : "date-time"
          },
          "basePrice" : {
            "type" : "integer",
            "format" : "int32"
          },
          "format" : {
            "type" : "string"
          },
          "impact" : {
            "$ref" : "#/components/schemas/Impact"
          },
          "minIncrement" : {
            "type" : "integer",
            "format" : "int32"
          },
          "oversPerSide" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playingSide" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playoffFormat" : {
            "type" : "string"
          },
          "purse" : {
            "type" : "integer",
            "format" : "int32"
          },
          "roundRobin" : {
            "type" : "string"
          },
          "squadSize" : {
            "type" : "integer",
            "format" : "int32"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          },
          "teamCount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teams" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/PublicTeam"
            }
          },
          "tournamentName" : {
            "type" : "string"
          }
        }
      },
      "PublicTeam" : {
        "type" : "object",
        "properties" : {
          "logoUrl" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "position" : {
            "type" : "integer",
            "format" : "int32"
          },
          "shortCode" : {
            "type" : "string"
          }
        }
      },
      "QualificationOutlookView" : {
        "type" : "object",
        "properties" : {
          "active" : {
            "type" : "boolean"
          },
          "cutoff" : {
            "type" : "integer",
            "format" : "int32"
          },
          "inactiveReason" : {
            "type" : "string"
          },
          "officialMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "requiredMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teams" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/TeamOutlookView"
            }
          },
          "totalMatches" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "Range" : {
        "type" : "object",
        "properties" : {
          "max" : {
            "type" : "integer",
            "format" : "int32"
          },
          "min" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "ReasonRequest" : {
        "type" : "object",
        "properties" : {
          "reason" : {
            "type" : "string"
          }
        }
      },
      "RecordDrawRequest" : {
        "type" : "object",
        "properties" : {
          "orderedTeamIds" : {
            "type" : "array",
            "items" : {
              "type" : "string",
              "format" : "uuid"
            }
          },
          "reason" : {
            "type" : "string"
          },
          "tiedGroupKey" : {
            "type" : "string"
          }
        }
      },
      "RefundRequest" : {
        "type" : "object",
        "properties" : {
          "reason" : {
            "type" : "string"
          },
          "refundAmount" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "RefundView" : {
        "type" : "object",
        "properties" : {
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "applicantName" : {
            "type" : "string"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "proposedAmount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "reasonCode" : {
            "type" : "string"
          },
          "reasonText" : {
            "type" : "string"
          },
          "recordedAmount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "recordedAt" : {
            "type" : "string",
            "format" : "date-time"
          }
        }
      },
      "RegenerateResult" : {
        "type" : "object",
        "properties" : {
          "added" : {
            "type" : "integer",
            "format" : "int32"
          },
          "matches" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/MatchView"
            }
          },
          "removed" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "RegisterResult" : {
        "type" : "object",
        "properties" : {
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "message" : {
            "type" : "string"
          }
        }
      },
      "RegistrationInfo" : {
        "type" : "object",
        "properties" : {
          "photoRequired" : {
            "type" : "boolean"
          },
          "registrationFeeInr" : {
            "type" : "integer",
            "format" : "int32"
          },
          "tournamentName" : {
            "type" : "string"
          }
        }
      },
      "RenameRequest" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          }
        }
      },
      "RepeatBowlerConfirmationRequest" : {
        "type" : "object",
        "properties" : {
          "confirmed" : {
            "type" : "boolean"
          },
          "overNumber" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "ReplaceWinnerRequest" : {
        "type" : "object",
        "properties" : {
          "newWinnerTeamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "ReplacementCandidate" : {
        "type" : "object",
        "properties" : {
          "declaredBatting" : {
            "type" : "boolean"
          },
          "declaredBowling" : {
            "type" : "boolean"
          },
          "eligibleRoles" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          }
        }
      },
      "ResetAuctionRequest" : {
        "type" : "object",
        "properties" : {
          "confirmText" : {
            "type" : "string"
          },
          "reason" : {
            "type" : "string"
          }
        }
      },
      "ResolveRequest" : {
        "type" : "object",
        "properties" : {
          "code" : {
            "type" : "string"
          }
        }
      },
      "Resolved" : {
        "type" : "object",
        "properties" : {
          "tournamentId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "tournamentName" : {
            "type" : "string"
          }
        }
      },
      "RolePool" : {
        "type" : "object",
        "properties" : {
          "allRounder" : {
            "$ref" : "#/components/schemas/Range"
          },
          "batsman" : {
            "$ref" : "#/components/schemas/Range"
          },
          "bowler" : {
            "$ref" : "#/components/schemas/Range"
          }
        }
      },
      "RoleStatus" : {
        "type" : "object",
        "properties" : {
          "approved" : {
            "type" : "integer",
            "format" : "int32"
          },
          "max" : {
            "type" : "integer",
            "format" : "int32"
          },
          "min" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "RosterEntry" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "Rules" : {
        "type" : "object",
        "properties" : {
          "arMax" : {
            "type" : "integer",
            "format" : "int32"
          },
          "arMin" : {
            "type" : "integer",
            "format" : "int32"
          },
          "basePrice" : {
            "type" : "integer",
            "format" : "int32"
          },
          "batMax" : {
            "type" : "integer",
            "format" : "int32"
          },
          "batMin" : {
            "type" : "integer",
            "format" : "int32"
          },
          "bowlMax" : {
            "type" : "integer",
            "format" : "int32"
          },
          "bowlMin" : {
            "type" : "integer",
            "format" : "int32"
          },
          "bowlingPattern" : {
            "type" : "array",
            "items" : {
              "type" : "integer",
              "format" : "int32"
            }
          },
          "bowlingPatternType" : {
            "type" : "string",
            "enum" : [ "FRESH_EVERY_OVER", "CUSTOM" ]
          },
          "format" : {
            "type" : "string",
            "enum" : [ "LEAGUE", "KNOCKOUT", "LEAGUE_PLAYOFFS" ]
          },
          "freeHit" : {
            "type" : "boolean"
          },
          "lastBatterPlaysAlone" : {
            "type" : "boolean"
          },
          "minIncrement" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mvpPointsDot" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mvpPointsRun" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mvpPointsWicket" : {
            "type" : "integer",
            "format" : "int32"
          },
          "outlookThresholdPct" : {
            "type" : "integer",
            "format" : "int32"
          },
          "oversPerSide" : {
            "type" : "integer",
            "format" : "int32"
          },
          "photoRequired" : {
            "type" : "boolean"
          },
          "playingSide" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playoffFormat" : {
            "type" : "string",
            "enum" : [ "TOP4", "IPL", "TOP2" ]
          },
          "pointsLoss" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pointsNoResult" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pointsTie" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pointsWin" : {
            "type" : "integer",
            "format" : "int32"
          },
          "purse" : {
            "type" : "integer",
            "format" : "int32"
          },
          "refundAfterAuctionStart" : {
            "type" : "string",
            "enum" : [ "FULL", "NONE" ]
          },
          "refundBeforeAuction" : {
            "type" : "string",
            "enum" : [ "FULL", "NONE" ]
          },
          "refundReleasedUnapproved" : {
            "type" : "string",
            "enum" : [ "FULL", "NONE" ]
          },
          "registrationFeeInr" : {
            "type" : "integer",
            "format" : "int32"
          },
          "roundRobin" : {
            "type" : "string",
            "enum" : [ "SINGLE", "DOUBLE" ]
          },
          "soloRunCounting" : {
            "type" : "string",
            "enum" : [ "ALL", "PAIRS_ONLY" ]
          },
          "squadSize" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamCount" : {
            "type" : "integer",
            "format" : "int32"
          },
          "tieBreakers" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "tiePolicy" : {
            "type" : "string",
            "enum" : [ "LEAGUE_POINT_KNOCKOUT_SUPER_OVER", "SUPER_OVER_ALWAYS" ]
          },
          "topupFeeInr" : {
            "type" : "integer",
            "format" : "int32"
          },
          "topupMax" : {
            "type" : "integer",
            "format" : "int32"
          },
          "topupPoints" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "RulesView" : {
        "type" : "object",
        "properties" : {
          "impact" : {
            "$ref" : "#/components/schemas/Impact"
          },
          "locks" : {
            "type" : "object",
            "additionalProperties" : {
              "$ref" : "#/components/schemas/Lock"
            }
          },
          "rules" : {
            "$ref" : "#/components/schemas/Rules"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          },
          "warnings" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/Violation"
            }
          }
        }
      },
      "SaveRequest" : {
        "type" : "object",
        "properties" : {
          "includeTeams" : {
            "type" : "boolean"
          },
          "name" : {
            "type" : "string"
          }
        }
      },
      "ScoreView" : {
        "type" : "object",
        "properties" : {
          "legalBalls" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "ScorerCreateRequest" : {
        "type" : "object",
        "properties" : {
          "username" : {
            "type" : "string"
          }
        }
      },
      "ScorerHome" : {
        "type" : "object",
        "properties" : {
          "tournamentId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "tournamentName" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          },
          "viewerCode" : {
            "type" : "string"
          }
        }
      },
      "ScorerLoginResponse" : {
        "type" : "object",
        "properties" : {
          "mustChangePassword" : {
            "type" : "boolean"
          },
          "tournamentId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "tournamentName" : {
            "type" : "string"
          }
        }
      },
      "ScorerView" : {
        "type" : "object",
        "properties" : {
          "status" : {
            "type" : "string"
          },
          "username" : {
            "type" : "string"
          }
        }
      },
      "SetPriceGroupRequest" : {
        "type" : "object",
        "properties" : {
          "priceGroupId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "Source" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "type" : {
            "type" : "string"
          }
        }
      },
      "SquadAlreadyRecorded" : {
        "type" : "object",
        "properties" : {
          "alreadyRecorded" : {
            "type" : "boolean"
          },
          "member" : {
            "$ref" : "#/components/schemas/SquadMemberView"
          }
        }
      },
      "SquadBlockedRole" : {
        "type" : "object",
        "properties" : {
          "reason" : {
            "type" : "string"
          },
          "role" : {
            "type" : "string"
          }
        }
      },
      "SquadMemberView" : {
        "type" : "object",
        "properties" : {
          "acquiredVia" : {
            "type" : "string"
          },
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "jerseySize" : {
            "type" : "string"
          },
          "memberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          },
          "price" : {
            "type" : "integer",
            "format" : "int32"
          },
          "replacesMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "role" : {
            "type" : "string"
          },
          "round" : {
            "type" : "integer",
            "format" : "int32"
          },
          "status" : {
            "type" : "string"
          }
        }
      },
      "SquadPurseEntryView" : {
        "type" : "object",
        "properties" : {
          "at" : {
            "type" : "string",
            "format" : "date-time"
          },
          "kind" : {
            "type" : "string"
          },
          "points" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "SquadReplaceRequest" : {
        "type" : "object",
        "properties" : {
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "role" : {
            "type" : "string"
          }
        }
      },
      "SquadReplaceResult" : {
        "type" : "object",
        "properties" : {
          "alreadyRecorded" : {
            "type" : "boolean"
          },
          "squad" : {
            "$ref" : "#/components/schemas/SquadView"
          }
        }
      },
      "SquadReplacementCandidate" : {
        "type" : "object",
        "properties" : {
          "allowedRoles" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "applicantId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "blockedRoles" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/SquadBlockedRole"
            }
          },
          "declaredBatting" : {
            "type" : "boolean"
          },
          "declaredBowling" : {
            "type" : "boolean"
          },
          "name" : {
            "type" : "string"
          }
        }
      },
      "SquadView" : {
        "type" : "object",
        "properties" : {
          "members" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/SquadMemberView"
            }
          },
          "pointsLeft" : {
            "type" : "integer",
            "format" : "int32"
          },
          "pointsStart" : {
            "type" : "integer",
            "format" : "int32"
          },
          "refunded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "spent" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "topups" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "SquadWithdrawRequest" : {
        "type" : "object",
        "properties" : {
          "reason" : {
            "type" : "string"
          },
          "refundAmount" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "SseEmitter" : {
        "type" : "object",
        "properties" : {
          "timeout" : {
            "type" : "integer",
            "format" : "int64"
          }
        }
      },
      "StandingsDetailView" : {
        "type" : "object",
        "properties" : {
          "hasUnresolvedCutoffTie" : {
            "type" : "boolean"
          },
          "hasUnresolvedTie" : {
            "type" : "boolean"
          },
          "rows" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/StandingsDetailedRowView"
            }
          },
          "unresolvedTiedGroups" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/StandingsTiedGroupView"
            }
          }
        }
      },
      "StandingsDetailedRowView" : {
        "type" : "object",
        "properties" : {
          "drawApplied" : {
            "type" : "boolean"
          },
          "logoUrl" : {
            "type" : "string"
          },
          "lost" : {
            "type" : "integer",
            "format" : "int32"
          },
          "noResult" : {
            "type" : "integer",
            "format" : "int32"
          },
          "nrr" : {
            "type" : "number",
            "format" : "double"
          },
          "nrrDetails" : {
            "type" : "array",
            "items" : {
              "$ref" : "#/components/schemas/StandingsMatchNrrView"
            }
          },
          "played" : {
            "type" : "integer",
            "format" : "int32"
          },
          "points" : {
            "type" : "integer",
            "format" : "int32"
          },
          "rank" : {
            "type" : "integer",
            "format" : "int32"
          },
          "shortCode" : {
            "type" : "string"
          },
          "soLosses" : {
            "type" : "integer",
            "format" : "int32"
          },
          "soWins" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "tied" : {
            "type" : "integer",
            "format" : "int32"
          },
          "tiedGroupKey" : {
            "type" : "string"
          },
          "woLosses" : {
            "type" : "integer",
            "format" : "int32"
          },
          "woWins" : {
            "type" : "integer",
            "format" : "int32"
          },
          "won" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "StandingsMatchNrrView" : {
        "type" : "object",
        "properties" : {
          "allOutQuotaApplied" : {
            "type" : "boolean"
          },
          "ballsBowled" : {
            "type" : "number",
            "format" : "double"
          },
          "ballsFaced" : {
            "type" : "number",
            "format" : "double"
          },
          "excludedFromNrr" : {
            "type" : "boolean"
          },
          "matchId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "opponentName" : {
            "type" : "string"
          },
          "outcomeCode" : {
            "type" : "string"
          },
          "resultType" : {
            "type" : "string"
          },
          "runsConceded" : {
            "type" : "integer",
            "format" : "int32"
          },
          "runsScored" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "StandingsRow" : {
        "type" : "object",
        "properties" : {
          "lost" : {
            "type" : "integer",
            "format" : "int32"
          },
          "noResult" : {
            "type" : "integer",
            "format" : "int32"
          },
          "nrr" : {
            "type" : "number",
            "format" : "double"
          },
          "played" : {
            "type" : "integer",
            "format" : "int32"
          },
          "points" : {
            "type" : "integer",
            "format" : "int32"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "tied" : {
            "type" : "integer",
            "format" : "int32"
          },
          "won" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "StandingsTiedGroupView" : {
        "type" : "object",
        "properties" : {
          "teamIds" : {
            "type" : "array",
            "items" : {
              "type" : "string",
              "format" : "uuid"
            }
          },
          "teamNames" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "tiedGroupKey" : {
            "type" : "string"
          }
        }
      },
      "SuperOverOutcomeRequest" : {
        "type" : "object",
        "properties" : {
          "roundNumber" : {
            "type" : "integer",
            "format" : "int32"
          },
          "tiedAgain" : {
            "type" : "boolean"
          },
          "winnerTeamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "SuperOverStartRequest" : {
        "type" : "object",
        "properties" : {
          "teamABatters" : {
            "type" : "array",
            "items" : {
              "type" : "string",
              "format" : "uuid"
            }
          },
          "teamABowler" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamBBatters" : {
            "type" : "array",
            "items" : {
              "type" : "string",
              "format" : "uuid"
            }
          },
          "teamBBowler" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "TeamOutlookView" : {
        "type" : "object",
        "properties" : {
          "currentPoints" : {
            "type" : "integer",
            "format" : "int32"
          },
          "dependencies" : {
            "type" : "array",
            "items" : {
              "type" : "string"
            }
          },
          "maxPossiblePoints" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mayComeDownToNrr" : {
            "type" : "boolean"
          },
          "nrrMarginHint" : {
            "$ref" : "#/components/schemas/NrrMarginHint"
          },
          "remainingMatches" : {
            "type" : "integer",
            "format" : "int32"
          },
          "shortCode" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          },
          "statusLabel" : {
            "type" : "string"
          },
          "summary" : {
            "type" : "string"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "winsNeededToGuarantee" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "TeamUpdateRequest" : {
        "type" : "object",
        "properties" : {
          "name" : {
            "type" : "string"
          },
          "shortCode" : {
            "type" : "string"
          }
        }
      },
      "TeamView" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "logoUrl" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "position" : {
            "type" : "integer",
            "format" : "int32"
          },
          "shortCode" : {
            "type" : "string"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "TemplateSummary" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "includesTeams" : {
            "type" : "boolean"
          },
          "name" : {
            "type" : "string"
          },
          "summary" : {
            "type" : "string"
          },
          "updatedAt" : {
            "type" : "string",
            "format" : "date-time"
          }
        }
      },
      "TopPerformer" : {
        "type" : "object",
        "properties" : {
          "dots" : {
            "type" : "integer",
            "format" : "int32"
          },
          "mvpPoints" : {
            "type" : "integer",
            "format" : "int32"
          },
          "playerName" : {
            "type" : "string"
          },
          "runs" : {
            "type" : "integer",
            "format" : "int32"
          },
          "squadMemberId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "teamName" : {
            "type" : "string"
          },
          "wickets" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "TossRequest" : {
        "type" : "object",
        "properties" : {
          "decision" : {
            "type" : "string"
          },
          "wonByTeamId" : {
            "type" : "string",
            "format" : "uuid"
          }
        }
      },
      "TournamentDetail" : {
        "type" : "object",
        "properties" : {
          "createdAt" : {
            "type" : "string",
            "format" : "date-time"
          },
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "milestones" : {
            "$ref" : "#/components/schemas/Milestones"
          },
          "name" : {
            "type" : "string"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          },
          "version" : {
            "type" : "integer",
            "format" : "int32"
          }
        }
      },
      "TournamentSummary" : {
        "type" : "object",
        "properties" : {
          "id" : {
            "type" : "string",
            "format" : "uuid"
          },
          "name" : {
            "type" : "string"
          },
          "nextStep" : {
            "$ref" : "#/components/schemas/NextStep"
          },
          "stage" : {
            "type" : "string"
          },
          "status" : {
            "type" : "string"
          }
        }
      },
      "UpdateApplicantRequest" : {
        "type" : "object",
        "properties" : {
          "declaredBatting" : {
            "type" : "boolean"
          },
          "declaredBowling" : {
            "type" : "boolean"
          },
          "jerseySize" : {
            "type" : "string"
          },
          "name" : {
            "type" : "string"
          },
          "phone" : {
            "type" : "string"
          }
        }
      },
      "Violation" : {
        "type" : "object",
        "properties" : {
          "code" : {
            "type" : "string"
          },
          "field" : {
            "type" : "string"
          },
          "message" : {
            "type" : "string"
          },
          "params" : {
            "type" : "object",
            "additionalProperties" : { }
          }
        }
      },
      "WalkoverRequest" : {
        "type" : "object",
        "properties" : {
          "presentTeamId" : {
            "type" : "string",
            "format" : "uuid"
          },
          "reason" : {
            "type" : "string"
          }
        }
      }
    }
  }
}
```
